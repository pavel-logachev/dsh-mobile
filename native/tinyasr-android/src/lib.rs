//! Android JNI bridge for Telegram's tinyasr (GPL-3.0-or-later).
//! Exposes both whole-utterance transcription and live streaming sessions over 16 kHz mono PCM16.

use std::fs;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::sync::Arc;

use jni::JNIEnv;
use jni::objects::{JClass, JShortArray, JString};
use jni::sys::{jint, jlong, jstring};
use tinyasr::{DEFAULT_BEAM, Event, Files, Models, Options, Session, Transcription, Word};

struct NativeModels {
    inner: Arc<Models>,
}

/// Holds both the Arc<Models> and a Session borrowing from it.
/// Field declaration order guarantees `session` is dropped BEFORE `_models`.
struct NativeSession {
    session: Option<Session<'static>>,
    _models: Arc<Models>,
}

impl Drop for NativeSession {
    fn drop(&mut self) {
        self.session.take();
    }
}

fn format_words(words: &[Word]) -> String {
    let mut out = String::new();
    for word in words {
        if word.text.is_empty() {
            continue;
        }
        if !out.is_empty() && !word.join {
            out.push(' ');
        }
        out.push_str(&word.text);
    }
    out
}

fn pcm16_to_f32(env: &JNIEnv, input: &JShortArray) -> Option<Vec<f32>> {
    let len = env.get_array_length(input).ok()?;
    if len <= 0 {
        return Some(Vec::new());
    }
    let mut raw = vec![0i16; len as usize];
    env.get_short_array_region(input, 0, &mut raw).ok()?;
    Some(raw.into_iter().map(|s| s as f32 / 32768.0).collect())
}

fn parse_langs(raw: &str) -> Vec<&str> {
    raw.split(',')
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .collect()
}

fn to_jstring(env: &JNIEnv, value: &str) -> jstring {
    env.new_string(value)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn events_to_wire(events: Vec<Event>) -> String {
    let mut committed = Vec::<Word>::new();
    let mut partial = Option::<Vec<Word>>::None;
    for event in events {
        match event {
            Event::Commit(words) => committed.extend(words),
            Event::Partial { mut open, tail } => {
                open.extend(tail);
                partial = Some(open);
            }
            Event::Language(_) | Event::Eou { .. } => {}
        }
    }
    let commit_text = format_words(&committed);
    let partial_text = partial.as_deref().map(format_words).unwrap_or_default();
    format!("{commit_text}\u{001F}{partial_text}")
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_dshmobile_app_voice_TinyAsrNative_nativeLoad(
    mut env: JNIEnv,
    _class: JClass,
    asr_path: JString,
    vad_path: JString,
    threads: jint,
) -> jlong {
    let result = catch_unwind(AssertUnwindSafe(|| -> Option<jlong> {
        let asr_file: String = env.get_string(&asr_path).ok()?.into();
        let vad_file: String = env.get_string(&vad_path).ok()?.into();
        let asr_bytes = fs::read(&asr_file).ok()?;
        let vad_bytes = fs::read(&vad_file).ok()?;
        let mut models = Models::load(Files {
            asr: &asr_bytes,
            vad: &vad_bytes,
        })
        .ok()?;
        let n = threads.clamp(1, 4) as usize;
        if n > 1 {
            models.set_threads(n);
        }
        let boxed = Box::new(NativeModels {
            inner: Arc::new(models),
        });
        Some(Box::into_raw(boxed) as jlong)
    }));
    result.ok().flatten().unwrap_or(0)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_dshmobile_app_voice_TinyAsrNative_nativeFree(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle == 0 {
        return;
    }
    let _ = catch_unwind(AssertUnwindSafe(|| unsafe {
        drop(Box::from_raw(handle as *mut NativeModels));
    }));
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_dshmobile_app_voice_TinyAsrNative_nativeTranscribe(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    pcm16: JShortArray,
    langs: JString,
) -> jstring {
    if handle == 0 {
        return to_jstring(&env, "");
    }
    let result = catch_unwind(AssertUnwindSafe(|| -> Option<String> {
        let models = unsafe { &*(handle as *const NativeModels) };
        let lang_str: String = env.get_string(&langs).ok()?.into();
        let samples = pcm16_to_f32(&env, &pcm16)?;
        if samples.is_empty() {
            return Some(String::new());
        }
        let lang_list = parse_langs(&lang_str);
        let transcription = Transcription::new(&models.inner, &samples, &lang_list, DEFAULT_BEAM);
        let mut all_words = Vec::<Word>::new();
        for piece in transcription {
            all_words.extend(piece);
        }
        Some(format_words(&all_words))
    }));
    let text = result.ok().flatten().unwrap_or_default();
    to_jstring(&env, &text)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_dshmobile_app_voice_TinyAsrNative_nativeSessionCreate(
    mut env: JNIEnv,
    _class: JClass,
    model_handle: jlong,
    langs: JString,
    start_lang: JString,
) -> jlong {
    if model_handle == 0 {
        return 0;
    }
    let result = catch_unwind(AssertUnwindSafe(|| -> Option<jlong> {
        let models_ref = unsafe { &*(model_handle as *const NativeModels) };
        let models_arc = Arc::clone(&models_ref.inner);
        let lang_str: String = env.get_string(&langs).ok()?.into();
        let start_str: String = env.get_string(&start_lang).ok()?.into();
        let lang_list = parse_langs(&lang_str);
        let mut options = Options::default();
        options.start_lang = start_str;
        options.low_cpu = true;
        // SAFETY: `models_arc` stays alive inside `NativeSession` at a stable heap address (Arc)
        // and `session` is dropped strictly before `_models` in `NativeSession::drop`.
        let static_models: &'static Models = unsafe { &*(Arc::as_ptr(&models_arc)) };
        let session = Session::new(static_models, &lang_list, options);
        let boxed = Box::new(NativeSession {
            session: Some(session),
            _models: models_arc,
        });
        Some(Box::into_raw(boxed) as jlong)
    }));
    result.ok().flatten().unwrap_or(0)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_dshmobile_app_voice_TinyAsrNative_nativeSessionPush(
    env: JNIEnv,
    _class: JClass,
    session_handle: jlong,
    pcm16: JShortArray,
) -> jstring {
    if session_handle == 0 {
        return to_jstring(&env, "\u{001F}");
    }
    let result = catch_unwind(AssertUnwindSafe(|| -> Option<String> {
        let holder = unsafe { &mut *(session_handle as *mut NativeSession) };
        let samples = pcm16_to_f32(&env, &pcm16)?;
        if samples.is_empty() {
            return Some("\u{001F}".to_string());
        }
        let session = holder.session.as_mut()?;
        let events = session.push(&samples);
        Some(events_to_wire(events))
    }));
    let wire = result.ok().flatten().unwrap_or_else(|| "\u{001F}".to_string());
    to_jstring(&env, &wire)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_dshmobile_app_voice_TinyAsrNative_nativeSessionFinish(
    env: JNIEnv,
    _class: JClass,
    session_handle: jlong,
) -> jstring {
    if session_handle == 0 {
        return to_jstring(&env, "\u{001F}");
    }
    let result = catch_unwind(AssertUnwindSafe(|| -> Option<String> {
        let mut holder = unsafe { Box::from_raw(session_handle as *mut NativeSession) };
        let events = holder.session.as_mut()?.finish();
        Some(events_to_wire(events))
    }));
    let wire = result.ok().flatten().unwrap_or_else(|| "\u{001F}".to_string());
    to_jstring(&env, &wire)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_dshmobile_app_voice_TinyAsrNative_nativeSessionCancel(
    _env: JNIEnv,
    _class: JClass,
    session_handle: jlong,
) {
    if session_handle == 0 {
        return;
    }
    let _ = catch_unwind(AssertUnwindSafe(|| unsafe {
        drop(Box::from_raw(session_handle as *mut NativeSession));
    }));
}
