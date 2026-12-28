import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { realpathSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { declaredDshVersion, supportedOpenSsl } from '../src/setup-direct.ts';

test('identity setup accepts the verified OpenSSL majors only', () => {
  for (const version of ['OpenSSL 3.0.15 3 Sep 2024', 'OpenSSL 3.5.9 1 Dec 2026 (Library: OpenSSL 3.5.9)', 'OpenSSL 4.1.0 1 Dec 2026']) assert.equal(supportedOpenSsl(version), true, version);
  for (const version of ['OpenSSL 1.1.1w  11 Sep 2023', 'OpenSSL 5.0.0', 'OpenSSL 30.1.0', 'LibreSSL 3.9.2', 'openssl 3.5.9', '', ' OpenSSL 4.1.0']) assert.equal(supportedOpenSsl(version), false, version);
});

test('setup auto executes the actual PATH dsh launcher and rejects suffixes, ranges and failure', { skip: process.platform !== 'win32' }, async t => {
  const root = realpathSync.native(await mkdtemp(join(tmpdir(), 'dsh-mobile-version-')));
  const oldPath = process.env.PATH;
  t.after(async () => { process.env.PATH = oldPath; await rm(root, { recursive: true, force: true }); });
  const launcher = join(root, 'dsh.cmd');
  process.env.PATH = root + ';' + oldPath;
  await writeFile(launcher, '@echo off\r\necho 0.2.1-alpha.1\r\n');
  assert.equal(declaredDshVersion(), '0.2.1-alpha.1');
  await writeFile(launcher, '@echo off\r\necho 0.2.0-rc.2\r\n');
  assert.equal(declaredDshVersion(), '0.2.0-rc.2');
  await writeFile(launcher, '@echo off\r\necho 0.2.1-rc.5\r\n');
  assert.equal(declaredDshVersion(), '0.2.1-rc.5');
  for (const text of ['0.2.1-alpha.1 modified', '^0.2.1-alpha.1', '9.0.0']) {
    await writeFile(launcher, `@echo off\r\necho ${text.replace('^', '^^')}\r\n`);
    assert.throws(() => declaredDshVersion(), { code: 'unsupported_dsh_version' });
  }
  await writeFile(launcher, '@echo off\r\necho 0.2.1-alpha.1\r\nexit /b 1\r\n');
  assert.throws(() => declaredDshVersion(), { code: 'unsupported_dsh_version' });
});
