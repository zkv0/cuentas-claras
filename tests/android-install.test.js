import test from 'node:test';
import assert from 'node:assert/strict';
import { createInstallApp } from '../src/features/install.js';

test('ofrece el APK en ajustes de todos los navegadores y en la portada de Android', t => {
  const android = {userAgent: 'Mozilla/5.0 (Linux; Android 13; Mobile)'};
  const link = {hidden: true, hasAttribute: () => true};
  t.mock.method(link, 'hasAttribute');
  const configure = (agent, origin, available = true) => {
    t.mock.getter(globalThis, 'navigator', () => agent);
    globalThis.window = {location: {origin}, addEventListener() {}};
    globalThis.document = {getElementById: () => link};
    link.hidden = true;
    link.hasAttribute.mock.mockImplementation(() => available);
    const {apkDownloadLink} = createInstallApp({});
    return {ajustes: apkDownloadLink === link, portada: !link.hidden};
  };
  t.after(() => { delete globalThis.window; delete globalThis.document; });
  const web = 'https://ejemplo.com';
  assert.deepEqual(configure(android, web), {ajustes: true, portada: true});
  assert.deepEqual(configure({userAgentData: {platform: 'Android'}}, web), {ajustes: true, portada: true});
  assert.deepEqual(configure({userAgent: 'Mozilla/5.0 (iPhone)'}, web), {ajustes: true, portada: false});
  assert.deepEqual(configure({userAgentData: {platform: 'Windows'}}, web), {ajustes: true, portada: false});
  assert.deepEqual(configure(android, 'https://appassets.androidplatform.net'), {ajustes: false, portada: false});
  assert.deepEqual(configure(android, web, false), {ajustes: false, portada: false});
});
