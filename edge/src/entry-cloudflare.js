// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]
// ---- Cloudflare Workers entry (wrangler.toml: D1 binding "DB", cron trigger) ----
import { EdgeCtx, edgeConfig, handleEdge, makeStore, runMaintenance } from './api.js';

function cfCtx(env, exec) {
  return new EdgeCtx(makeStore(env), edgeConfig(env), 'cloudflare', (p) => exec.waitUntil(p));
}

export default {
  async fetch(request, env, exec) {
    return handleEdge(cfCtx(env, exec), request);
  },
  async scheduled(event, env, exec) {
    exec.waitUntil(runMaintenance(cfCtx(env, exec)));
  },
};
