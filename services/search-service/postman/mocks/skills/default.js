const http = require('http');
const SOURCE = 'SKILLS';
const key = 'search-' + SOURCE;
const send = (res, status, body, type = 'application/json') => {
  res.writeHead(status, { 'content-type': type });
  res.end(type === 'application/json' ? JSON.stringify(body) : body);
};
http.createServer(async (req, res) => {
  try {
    const url = new URL(req.url, 'http://localhost');
    if (req.method === 'POST' && url.pathname === '/__test/reset') {
      const data = req.body || {};
      await pm.state.set(key, { ...data, requests: 0 });
      return send(res, 200, { reset: true });
    }
    const state = (await pm.state.get(key)) || { items: [], requests: 0 };
    if (url.pathname === '/__test/stats') return send(res, 200, { requests: state.requests });
    if (req.method !== 'GET') return send(res, 501, { code: 'UNMODELED_OPERATION' });
    state.requests += 1;
    await pm.state.set(key, state);
    if (state.delayMs) await new Promise(resolve => setTimeout(resolve, state.delayMs));
    if (state.errorStatus) return send(res, state.errorStatus, state.html ? '<h1>upstream error</h1>' : { code: 'SIMULATED_FAILURE' }, state.html ? 'text/html' : 'application/json');
    if (/^\/api\/v1\/tutors\/[^/]+\/capability$/.test(url.pathname)) {
      if (state.expectedToken && req.headers.authorization !== 'Bearer ' + state.expectedToken)
        return send(res, 401, { code: 'INVALID_TEST_CREDENTIAL' });
      return send(res, 200, state.capability || {
        tutorUserId: url.pathname.split('/')[4], teachingPairs: [], skillIds: [], updatedAt: '2030-01-01T00:00:00Z'
      });
    }
    if (url.pathname !== '/internal/v1/search-export') return send(res, 501, { code: 'UNMODELED_OPERATION' });
    if (url.searchParams.get('source') !== SOURCE) return send(res, 400, { code: 'WRONG_OWNER' });
    const snapshotId = url.searchParams.get('snapshotId') || 'snapshot-1';
    if (snapshotId !== 'snapshot-1') return send(res, 410, { code: 'SNAPSHOT_EXPIRED' });
    const offset = Number(url.searchParams.get('cursor') || 0);
    const items = state.items || [];
    const size = state.pageSize || 1;
    return send(res, 200, {
      snapshotId: state.changedSnapshot ? 'different-snapshot' : snapshotId,
      items: items.slice(offset, offset + size),
      nextCursor: state.cursorLoop ? '0' : offset + size < items.length ? String(offset + size) : null
    });
  } catch (error) { send(res, 500, { code: 'MOCK_HANDLER_FAILED' }); }
}).listen(process.env.PORT || 4500);
