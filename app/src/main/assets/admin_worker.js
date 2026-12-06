const TOKEN = '__TOKEN__';

export default {
  async fetch(req, env) {
    const u = new URL(req.url);
    const h = { 'content-type': 'application/json' };
    const json = (o, s = 200) => new Response(JSON.stringify(o), { status: s, headers: h });
    const admin = u.searchParams.get('t') === TOKEN;

    if (u.pathname === '/r' && req.method === 'POST') {
      const b = await req.json().catch(() => ({}));
      const id = String(b.id || '').slice(0, 64);
      if (!id) return json({ error: 1 }, 400);
      const model = String(b.model || '').slice(0, 80);
      const old = await env.DB.get(id, 'json');
      const now = Date.now();
      const rec = old || { model, first: now, status: 'pending', seen: 0 };
      if (model) rec.model = model;
      if (admin && rec.status !== 'ok') rec.status = 'ok';
      // سقف نوشتن روزانه‌ی KV: فقط وقتی چیزی عوض شده یا چند ساعت گذشته
      if (!old || admin || now - (rec.seen || 0) > 6 * 3600 * 1000 || (old && old.model !== rec.model)) {
        rec.seen = now;
        await env.DB.put(id, JSON.stringify(rec));
      }
      return json({ status: rec.status });
    }

    if (u.pathname === '/list' && admin) {
      const l = await env.DB.list({ limit: 200 });
      const out = [];
      for (const k of l.keys) {
        const v = await env.DB.get(k.name, 'json');
        if (v) out.push({ id: k.name, ...v });
      }
      out.sort((a, b) => (b.seen || 0) - (a.seen || 0));
      return json({ devices: out });
    }

    if (u.pathname === '/set' && admin && req.method === 'POST') {
      const b = await req.json().catch(() => ({}));
      const id = String(b.id || '');
      if (!id) return json({ error: 1 }, 400);
      if (b.status === 'delete') { await env.DB.delete(id); return json({ ok: 1 }); }
      const v = await env.DB.get(id, 'json');
      if (!v) return json({ error: 2 }, 404);
      if (['ok', 'blocked', 'pending'].includes(b.status)) v.status = b.status;
      await env.DB.put(id, JSON.stringify(v));
      return json({ ok: 1 });
    }

    return new Response('Mirza', { status: 200 });
  },
};
