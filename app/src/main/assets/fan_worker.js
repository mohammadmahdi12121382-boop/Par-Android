import { connect } from 'cloudflare:sockets';

const UUID = '__UUID__';

export function parseVless(buf) {
  if (buf.length < 24) return null;
  const ver = buf[0];
  let id = '';
  for (let i = 1; i < 17; i++) id += buf[i].toString(16).padStart(2, '0');
  const want = UUID.replace(/-/g, '').toLowerCase();
  if (id !== want) return null;
  let p = 18 + buf[17];
  const cmd = buf[p++];
  const port = (buf[p] << 8) | buf[p + 1];
  p += 2;
  const atype = buf[p++];
  let host = '';
  if (atype === 1) {
    host = buf[p] + '.' + buf[p + 1] + '.' + buf[p + 2] + '.' + buf[p + 3];
    p += 4;
  } else if (atype === 2) {
    const l = buf[p++];
    host = new TextDecoder().decode(buf.slice(p, p + l));
    p += l;
  } else if (atype === 3) {
    const parts = [];
    for (let i = 0; i < 8; i++) parts.push(((buf[p + i * 2] << 8) | buf[p + i * 2 + 1]).toString(16));
    host = parts.join(':');
    p += 16;
  } else {
    return null;
  }
  return { ver, cmd, port, host, rest: buf.slice(p) };
}

async function dnsQuery(payload) {
  const r = await fetch('https://1.1.1.1/dns-query', {
    method: 'POST',
    headers: { 'content-type': 'application/dns-message', accept: 'application/dns-message' },
    body: payload,
  });
  return new Uint8Array(await r.arrayBuffer());
}

function handle(ws, early) {
  let sock = null;
  let writer = null;
  let first = true;
  let udp = false;
  let udpBuf = new Uint8Array(0);
  let udpHeader = null;
  let chain = Promise.resolve();

  const closeAll = () => {
    try { ws.close(); } catch (e) {}
    try { if (sock) sock.close(); } catch (e) {}
  };

  const feedUdp = async (chunk) => {
    const merged = new Uint8Array(udpBuf.length + chunk.length);
    merged.set(udpBuf, 0);
    merged.set(chunk, udpBuf.length);
    udpBuf = merged;
    while (udpBuf.length >= 2) {
      const l = (udpBuf[0] << 8) | udpBuf[1];
      if (udpBuf.length < 2 + l) break;
      const q = udpBuf.slice(2, 2 + l);
      udpBuf = udpBuf.slice(2 + l);
      const resp = await dnsQuery(q);
      const head = udpHeader ? udpHeader.length : 0;
      const out = new Uint8Array(head + 2 + resp.length);
      if (udpHeader) out.set(udpHeader, 0);
      out[head] = (resp.length >> 8) & 255;
      out[head + 1] = resp.length & 255;
      out.set(resp, head + 2);
      udpHeader = null;
      ws.send(out);
    }
  };

  const onData = async (data) => {
    const buf = new Uint8Array(data);
    if (!first) {
      if (udp) await feedUdp(buf);
      else await writer.write(buf);
      return;
    }
    first = false;
    const h = parseVless(buf);
    if (!h) { closeAll(); return; }
    if (h.cmd === 2) {
      if (h.port !== 53) { closeAll(); return; }
      udp = true;
      udpHeader = new Uint8Array([h.ver, 0]);
      await feedUdp(h.rest);
      return;
    }
    if (h.cmd !== 1) { closeAll(); return; }
    sock = connect({ hostname: h.host, port: h.port });
    writer = sock.writable.getWriter();
    if (h.rest.length) await writer.write(h.rest);
    let sent = false;
    sock.readable.pipeTo(new WritableStream({
      write(chunk) {
        if (!sent) {
          sent = true;
          const out = new Uint8Array(2 + chunk.length);
          out[0] = h.ver;
          out[1] = 0;
          out.set(chunk, 2);
          ws.send(out);
        } else {
          ws.send(chunk);
        }
      },
      close() { closeAll(); },
      abort() { closeAll(); },
    })).catch(closeAll);
  };

  if (early) chain = chain.then(() => onData(early)).catch(closeAll);
  ws.addEventListener('message', (e) => {
    chain = chain.then(() => onData(e.data)).catch(closeAll);
  });
  ws.addEventListener('close', closeAll);
  ws.addEventListener('error', closeAll);
}

export default {
  async fetch(req) {
    if (req.headers.get('Upgrade') !== 'websocket') {
      return new Response('Mirza', { status: 200 });
    }
    const pair = new WebSocketPair();
    const client = pair[0];
    const server = pair[1];
    server.accept();
    // early data (ed=2560): اولین بسته توی هدر Sec-WebSocket-Protocol میاد → یک رفت‌وبرگشت کمتر، پینگ پایین‌تر
    const proto = req.headers.get('Sec-WebSocket-Protocol');
    let early = null;
    if (proto) {
      try {
        const b = atob(proto.replace(/-/g, '+').replace(/_/g, '/'));
        early = Uint8Array.from(b, (c) => c.charCodeAt(0)).buffer;
      } catch (e) {}
    }
    handle(server, early);
    const headers = proto ? { 'Sec-WebSocket-Protocol': proto } : {};
    return new Response(null, { status: 101, webSocket: client, headers });
  },
};
