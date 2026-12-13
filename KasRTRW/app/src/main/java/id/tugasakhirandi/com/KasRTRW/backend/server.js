'use strict';
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

// ---- muat .env (tanpa dependency tambahan) ----
(function loadEnv() {
  try {
    const t = fs.readFileSync(path.join(__dirname, '.env'), 'utf8');
    t.split(/\r?\n/).forEach((l) => {
      const m = l.match(/^\s*([A-Z0-9_]+)\s*=\s*(.*?)\s*$/);
      if (m && !(m[1] in process.env)) process.env[m[1]] = m[2].replace(/^["']|["']$/g, '');
    });
  } catch (e) { /* .env opsional */ }
})();

const express = require('express');
const jwt = require('jsonwebtoken');
const bcrypt = require('bcryptjs');
const db = require('./db');

const PORT = Number(process.env.PORT) || 3000;
const KODE_RT = process.env.KODE_RT || 'RTRW2026';
const SECRET = (() => {
  if (process.env.JWT_SECRET) return process.env.JWT_SECRET;
  const f = path.join(__dirname, 'data', 'secret.txt');
  try { return fs.readFileSync(f, 'utf8').trim(); } catch (e) { /* buat baru */ }
  const s = crypto.randomBytes(32).toString('hex');
  fs.mkdirSync(path.dirname(f), { recursive: true });
  fs.writeFileSync(f, s);
  return s;
})();

const app = express();
app.use(express.json({ limit: '6mb' }));

// ---------- helper ----------
const uuid = () => crypto.randomUUID();
const ok = (res, data) => res.json({ ok: true, data });
const fail = (res, code, msg) => res.status(code).json({ ok: false, error: msg });
const str = (v, max = 200) => String(v == null ? '' : v).trim().slice(0, max);
const pad = (n) => String(n).padStart(2, '0');
const bulanKey = (ms) => { const d = new Date(ms); return d.getFullYear() + '-' + pad(d.getMonth() + 1); };
const net = (t) => (t.tipe === 'MASUK' ? t.jumlah : -t.jumlah);
const saldoAll = () => db.data.transaksi.reduce((a, t) => a + net(t), 0);
const byNama = (a, b) => String(a.nama).toLowerCase().localeCompare(String(b.nama).toLowerCase());
const pub = (t) => { const { foto, ...r } = t; return { ...r, hasFoto: !!foto }; };
const keyOf = (w) => w.noKk || w.id;

function jatuhTempo(periode, hari) {
  const [y, m] = periode.split('-').map(Number);
  const maks = new Date(y, m, 0).getDate();
  return new Date(y, m - 1, Math.min(Math.max(hari, 1), maks), 23, 59, 0, 0).getTime();
}

const wrap = (fn) => (req, res) => {
  try {
    const r = fn(req, res);
    if (r && typeof r.catch === 'function') {
      r.catch((e) => { console.error(e); if (!res.headersSent) fail(res, 500, 'Kesalahan server'); });
    }
  } catch (e) {
    console.error(e);
    if (!res.headersSent) fail(res, 500, 'Kesalahan server');
  }
};

function auth(req, res, next) {
  const h = req.headers.authorization || '';
  const t = h.startsWith('Bearer ') ? h.slice(7) : '';
  try {
    const p = jwt.verify(t, SECRET);
    const u = db.data.users.find((x) => x.id === p.id);
    if (!u) return fail(res, 401, 'Sesi tidak valid, silakan login ulang');
    req.user = u;
    next();
  } catch (e) {
    fail(res, 401, 'Sesi berakhir, silakan login ulang');
  }
}
// Hak akses dipaksa di server, bukan hanya disembunyikan di UI.
const rt = (req, res, next) => (req.user.role === 'rt' ? next() : fail(res, 403, 'Hanya RT yang boleh melakukan ini'));

const myWarga = (u) => db.data.warga.find((w) => w.email && w.email === u.email);
const myKey = (u) => { const w = myWarga(u); return w ? keyOf(w) : ''; };
const sessionOf = (u) => ({
  token: jwt.sign({ id: u.id }, SECRET, { expiresIn: '30d' }),
  user: { id: u.id, nama: u.nama, email: u.email, role: u.role }
});

// ---------- umum ----------
app.get('/api/ping', (req, res) => ok(res, { name: 'KasRTRW', paymentConfigured: !!MID_KEY() }));

// ---------- auth ----------
app.post('/api/auth/register', wrap((req, res) => {
  const b = req.body || {};
  const em = str(b.email, 100).toLowerCase();
  if (str(b.nama, 100).length < 2) return fail(res, 400, 'Nama wajib diisi');
  if (!/^\S+@\S+\.\S+$/.test(em)) return fail(res, 400, 'Email tidak valid');
  if (String(b.password || '').length < 6) return fail(res, 400, 'Password minimal 6 karakter');
  if (!['rt', 'warga'].includes(b.role)) return fail(res, 400, 'Peran tidak valid');
  if (b.role === 'rt' && b.kode !== KODE_RT) return fail(res, 403, 'Kode RT salah');
  if (db.data.users.some((u) => u.email === em)) return fail(res, 409, 'Email sudah terdaftar');
  const u = { id: uuid(), nama: str(b.nama, 100), email: em, role: b.role, passHash: bcrypt.hashSync(String(b.password), 10), createdAt: Date.now() };
  db.data.users.push(u);
  db.save();
  ok(res, sessionOf(u));
}));

app.post('/api/auth/login', wrap((req, res) => {
  const b = req.body || {};
  const em = str(b.email, 100).toLowerCase();
  const u = db.data.users.find((x) => x.email === em);
  if (!u || !bcrypt.compareSync(String(b.password || ''), u.passHash)) return fail(res, 401, 'Email atau password salah');
  ok(res, sessionOf(u));
}));

app.get('/api/me', auth, wrap((req, res) => {
  const u = req.user;
  ok(res, { id: u.id, nama: u.nama, email: u.email, role: u.role, warga: myWarga(u) || null });
}));

// ---------- warga & keluarga ----------
function wargaFrom(b) {
  return {
    nama: str(b.nama, 100), noKk: str(b.noKk, 30), hubungan: str(b.hubungan, 30) || 'Anggota',
    alamat: str(b.alamat, 200), noHp: str(b.noHp, 30), email: str(b.email, 100).toLowerCase()
  };
}
function validWarga(w) {
  if (!w.nama) return 'Nama wajib diisi';
  if (w.email && !/^\S+@\S+\.\S+$/.test(w.email)) return 'Email tidak valid';
  return null;
}
app.get('/api/warga', auth, rt, wrap((req, res) => ok(res, db.data.warga.slice().sort(byNama))));
app.post('/api/warga', auth, rt, wrap((req, res) => {
  const w = wargaFrom(req.body || {});
  const e = validWarga(w); if (e) return fail(res, 400, e);
  const row = { id: uuid(), ...w };
  db.data.warga.push(row); db.save(); ok(res, row);
}));
app.put('/api/warga/:id', auth, rt, wrap((req, res) => {
  const i = db.data.warga.findIndex((x) => x.id === req.params.id);
  if (i < 0) return fail(res, 404, 'Warga tidak ditemukan');
  const w = wargaFrom(req.body || {});
  const e = validWarga(w); if (e) return fail(res, 400, e);
  db.data.warga[i] = { id: req.params.id, ...w }; db.save(); ok(res, db.data.warga[i]);
}));
app.delete('/api/warga/:id', auth, rt, wrap((req, res) => {
  db.data.warga = db.data.warga.filter((x) => x.id !== req.params.id); db.save(); ok(res, true);
}));

function groups() {
  const m = new Map();
  for (const w of db.data.warga) {
    const k = keyOf(w);
    if (!m.has(k)) m.set(k, []);
    m.get(k).push(w);
  }
  return [...m.entries()].map(([key, list]) => {
    const kepala = list.find((w) => /kepala/i.test(w.hubungan)) || list[0];
    const akun = list.find((w) => /kepala/i.test(w.hubungan) && w.email) || list.find((w) => w.email) || {};
    return { key, list, kepala, email: akun.email || '' };
  });
}
app.get('/api/keluarga', auth, wrap((req, res) => {
  let g = groups();
  if (req.user.role !== 'rt') { const k = myKey(req.user); g = g.filter((x) => x.key === k); }
  ok(res, g.map((x) => ({
    key: x.key, noKk: x.kepala.noKk, kepala: x.kepala.nama, alamat: x.kepala.alamat,
    anggota: x.list.map((w) => ({ id: w.id, nama: w.nama, hubungan: w.hubungan }))
  })).sort((a, b) => a.kepala.localeCompare(b.kepala)));
}));

// ---------- jenis iuran ----------
function jenisFrom(b) {
  return { nama: str(b.nama, 60), nominal: Math.round(Number(b.nominal)), jatuhTempo: Math.round(Number(b.jatuhTempo)) };
}
function validJenis(j) {
  if (!j.nama) return 'Nama iuran wajib diisi';
  if (!(j.nominal > 0)) return 'Nominal harus lebih dari 0';
  if (!(j.jatuhTempo >= 1 && j.jatuhTempo <= 28)) return 'Tanggal jatuh tempo harus 1 sampai 28';
  return null;
}
app.get('/api/jenis', auth, wrap((req, res) => ok(res, db.data.jenis.slice().sort(byNama))));
app.post('/api/jenis', auth, rt, wrap((req, res) => {
  const j = jenisFrom(req.body || {}); const e = validJenis(j); if (e) return fail(res, 400, e);
  const row = { id: uuid(), ...j }; db.data.jenis.push(row); db.save(); ok(res, row);
}));
app.put('/api/jenis/:id', auth, rt, wrap((req, res) => {
  const i = db.data.jenis.findIndex((x) => x.id === req.params.id);
  if (i < 0) return fail(res, 404, 'Jenis iuran tidak ditemukan');
  const j = jenisFrom(req.body || {}); const e = validJenis(j); if (e) return fail(res, 400, e);
  db.data.jenis[i] = { id: req.params.id, ...j }; db.save(); ok(res, db.data.jenis[i]);
}));
app.delete('/api/jenis/:id', auth, rt, wrap((req, res) => {
  db.data.jenis = db.data.jenis.filter((x) => x.id !== req.params.id); db.save(); ok(res, true);
}));

// ---------- tagihan ----------
function lunasi(t, metode, oleh) {
  if (t.lunas) return;
  const now = Date.now();
  t.lunas = true; t.tanggalBayar = now; t.metode = metode;
  db.data.transaksi = db.data.transaksi.filter((x) => x.id !== 'iuran_' + t.id);
  db.data.transaksi.push({
    id: 'iuran_' + t.id, tipe: 'MASUK', jumlah: t.nominal, kategori: 'Iuran ' + t.jenisNama,
    keterangan: t.wargaNama + ' - ' + t.periode, tanggal: now, bulan: bulanKey(now),
    foto: '', tagihanId: t.id, dibuatOleh: oleh, metode
  });
}
const tagihanScope = (u) => {
  if (u.role === 'rt') return db.data.tagihan;
  const k = myKey(u);
  return k ? db.data.tagihan.filter((t) => t.keluargaKey === k) : [];
};
app.get('/api/tagihan', auth, wrap((req, res) => {
  const p = str(req.query.periode, 7);
  ok(res, tagihanScope(req.user).filter((t) => !p || t.periode === p));
}));
app.get('/api/tagihan/belum', auth, wrap((req, res) => {
  ok(res, tagihanScope(req.user).filter((t) => !t.lunas).sort((a, b) => a.jatuhTempo - b.jatuhTempo));
}));
app.post('/api/tagihan/generate', auth, rt, wrap((req, res) => {
  const periode = str((req.body || {}).periode, 7);
  if (!/^\d{4}-\d{2}$/.test(periode)) return fail(res, 400, 'Periode tidak valid');
  const g = groups();
  if (!g.length || !db.data.jenis.length) return fail(res, 400, 'Isi dulu Data Warga dan Jenis Iuran');
  const ada = new Set(db.data.tagihan.map((t) => t.id));
  let n = 0;
  for (const f of g) {
    for (const j of db.data.jenis) {
      const id = `${periode}_${f.key}_${j.id}`;
      if (ada.has(id)) continue;
      db.data.tagihan.push({
        id, keluargaKey: f.key, wargaNama: f.kepala.nama, wargaEmail: f.email,
        jenisId: j.id, jenisNama: j.nama, nominal: j.nominal, periode,
        jatuhTempo: jatuhTempo(periode, j.jatuhTempo), lunas: false, tanggalBayar: 0
      });
      n++;
    }
  }
  db.save();
  ok(res, { dibuat: n });
}));
app.post('/api/tagihan/:id/bayar', auth, rt, wrap((req, res) => {
  const t = db.data.tagihan.find((x) => x.id === req.params.id);
  if (!t) return fail(res, 404, 'Tagihan tidak ditemukan');
  lunasi(t, 'Tunai', req.user.nama); db.save(); ok(res, t);
}));
app.post('/api/tagihan/:id/batal', auth, rt, wrap((req, res) => {
  const t = db.data.tagihan.find((x) => x.id === req.params.id);
  if (!t) return fail(res, 404, 'Tagihan tidak ditemukan');
  t.lunas = false; t.tanggalBayar = 0; t.metode = '';
  db.data.transaksi = db.data.transaksi.filter((x) => x.tagihanId !== t.id);
  db.save(); ok(res, t);
}));

// ---------- transaksi ----------
app.get('/api/transaksi', auth, wrap((req, res) => {
  const tipe = str(req.query.tipe, 6);
  const l = db.data.transaksi.filter((t) => !tipe || t.tipe === tipe).sort((a, b) => b.tanggal - a.tanggal);
  ok(res, l.map(pub)); // warga: baca-saja (transparansi)
}));
app.get('/api/transaksi/:id', auth, wrap((req, res) => {
  const t = db.data.transaksi.find((x) => x.id === req.params.id);
  if (!t) return fail(res, 404, 'Transaksi tidak ditemukan');
  ok(res, t);
}));
app.post('/api/transaksi', auth, rt, wrap((req, res) => {
  const b = req.body || {};
  const jumlah = Math.round(Number(b.jumlah));
  if (!['MASUK', 'KELUAR'].includes(b.tipe)) return fail(res, 400, 'Jenis transaksi tidak valid');
  if (!(jumlah > 0)) return fail(res, 400, 'Jumlah harus lebih dari 0');
  if (!str(b.kategori, 60)) return fail(res, 400, 'Kategori wajib diisi');
  const tanggal = Number(b.tanggal) || Date.now();
  const foto = typeof b.foto === 'string' ? b.foto : '';
  if (foto.length > 1500000) return fail(res, 413, 'Foto terlalu besar');
  const row = {
    id: uuid(), tipe: b.tipe, jumlah, kategori: str(b.kategori, 60), keterangan: str(b.keterangan, 200),
    tanggal, bulan: bulanKey(tanggal), foto, tagihanId: '', dibuatOleh: req.user.nama
  };
  db.data.transaksi.push(row); db.save(); ok(res, pub(row));
}));
app.delete('/api/transaksi/:id', auth, rt, wrap((req, res) => {
  const t = db.data.transaksi.find((x) => x.id === req.params.id);
  if (!t) return fail(res, 404, 'Transaksi tidak ditemukan');
  if (t.tagihanId) return fail(res, 400, 'Pemasukan dari iuran dibatalkan lewat menu Iuran Warga');
  db.data.transaksi = db.data.transaksi.filter((x) => x.id !== t.id); db.save(); ok(res, true);
}));

// ---------- laporan ----------
app.get('/api/laporan/bulanan', auth, wrap((req, res) => {
  const periode = /^\d{4}-\d{2}$/.test(str(req.query.periode, 7)) ? str(req.query.periode, 7) : bulanKey(Date.now());
  const sebelum = db.data.transaksi.filter((t) => t.bulan < periode);
  const items = db.data.transaksi.filter((t) => t.bulan === periode).sort((a, b) => a.tanggal - b.tanggal);
  const saldoAwal = sebelum.reduce((a, t) => a + net(t), 0);
  const masuk = items.filter((t) => t.tipe === 'MASUK').reduce((a, t) => a + t.jumlah, 0);
  const keluar = items.filter((t) => t.tipe === 'KELUAR').reduce((a, t) => a + t.jumlah, 0);
  ok(res, { periode, saldoAwal, masuk, keluar, saldoAkhir: saldoAwal + masuk - keluar, items: items.map(pub) });
}));

function buckets(mode) {
  const now = new Date();
  const out = [];
  const nm = ['Jan', 'Feb', 'Mar', 'Apr', 'Mei', 'Jun', 'Jul', 'Agu', 'Sep', 'Okt', 'Nov', 'Des'];
  if (mode === 'harian') {
    for (let i = 13; i >= 0; i--) {
      const s = new Date(now.getFullYear(), now.getMonth(), now.getDate() - i);
      const e = new Date(now.getFullYear(), now.getMonth(), now.getDate() - i + 1);
      out.push({ label: pad(s.getDate()) + '/' + pad(s.getMonth() + 1), s: s.getTime(), e: e.getTime() });
    }
  } else if (mode === 'tahunan') {
    for (let i = 4; i >= 0; i--) {
      const y = now.getFullYear() - i;
      out.push({ label: String(y), s: new Date(y, 0, 1).getTime(), e: new Date(y + 1, 0, 1).getTime() });
    }
  } else {
    for (let m = 0; m < 12; m++) {
      out.push({ label: nm[m], s: new Date(now.getFullYear(), m, 1).getTime(), e: new Date(now.getFullYear(), m + 1, 1).getTime() });
    }
  }
  return out;
}
app.get('/api/laporan/chart', auth, wrap((req, res) => {
  const mode = ['harian', 'bulanan', 'tahunan'].includes(req.query.mode) ? req.query.mode : 'bulanan';
  const bs = buckets(mode);
  let run = db.data.transaksi.filter((t) => t.tanggal < bs[0].s).reduce((a, t) => a + net(t), 0);
  const labels = [], masuk = [], keluar = [], saldo = [];
  for (const b of bs) {
    let m = 0, k = 0;
    for (const t of db.data.transaksi) {
      if (t.tanggal >= b.s && t.tanggal < b.e) { if (t.tipe === 'MASUK') m += t.jumlah; else k += t.jumlah; }
    }
    run += m - k;
    labels.push(b.label); masuk.push(m); keluar.push(k); saldo.push(run);
  }
  ok(res, { mode, labels, masuk, keluar, saldo });
}));

// ---------- pengumuman & permohonan ----------
app.get('/api/pengumuman', auth, wrap((req, res) => ok(res, db.data.pengumuman.slice().sort((a, b) => b.tanggal - a.tanggal))));
app.post('/api/pengumuman', auth, rt, wrap((req, res) => {
  const b = req.body || {};
  if (!str(b.judul, 100) || !str(b.isi, 1000)) return fail(res, 400, 'Judul dan isi wajib diisi');
  const row = { id: uuid(), judul: str(b.judul, 100), isi: str(b.isi, 1000), tanggal: Date.now(), oleh: req.user.nama };
  db.data.pengumuman.push(row); db.save(); ok(res, row);
}));
app.delete('/api/pengumuman/:id', auth, rt, wrap((req, res) => {
  db.data.pengumuman = db.data.pengumuman.filter((x) => x.id !== req.params.id); db.save(); ok(res, true);
}));

app.get('/api/permohonan', auth, wrap((req, res) => {
  let l = db.data.permohonan;
  if (req.user.role !== 'rt') l = l.filter((p) => p.wargaEmail === req.user.email);
  ok(res, l.slice().sort((a, b) => b.tanggal - a.tanggal));
}));
app.post('/api/permohonan', auth, wrap((req, res) => {
  const b = req.body || {};
  if (req.user.role === 'rt') return fail(res, 403, 'Permohonan diajukan oleh warga');
  if (!str(b.jenis, 60) || !str(b.isi, 1000)) return fail(res, 400, 'Jenis dan isi permohonan wajib diisi');
  const row = { id: uuid(), wargaNama: req.user.nama, wargaEmail: req.user.email, jenis: str(b.jenis, 60), isi: str(b.isi, 1000), status: 'menunggu', tanggal: Date.now() };
  db.data.permohonan.push(row); db.save(); ok(res, row);
}));
app.post('/api/permohonan/:id/status', auth, rt, wrap((req, res) => {
  const p = db.data.permohonan.find((x) => x.id === req.params.id);
  if (!p) return fail(res, 404, 'Permohonan tidak ditemukan');
  if (!['disetujui', 'ditolak'].includes((req.body || {}).status)) return fail(res, 400, 'Status tidak valid');
  p.status = req.body.status; db.save(); ok(res, p);
}));

// ---------- dashboard ----------
app.get('/api/dashboard', auth, wrap((req, res) => {
  const bln = bulanKey(Date.now());
  const bulanIni = db.data.transaksi.filter((t) => t.bulan === bln);
  const masukBulan = bulanIni.filter((t) => t.tipe === 'MASUK').reduce((a, t) => a + t.jumlah, 0);
  const keluarBulan = bulanIni.filter((t) => t.tipe === 'KELUAR').reduce((a, t) => a + t.jumlah, 0);
  const recent = db.data.transaksi.slice().sort((a, b) => b.tanggal - a.tanggal).slice(0, 5).map(pub);
  const pengumuman = db.data.pengumuman.slice().sort((a, b) => b.tanggal - a.tanggal).slice(0, 3);
  const base = { role: req.user.role, nama: req.user.nama, saldo: saldoAll(), masukBulan, keluarBulan, recent, pengumuman };
  if (req.user.role === 'rt') {
    const belum = db.data.tagihan.filter((t) => !t.lunas);
    return ok(res, {
      ...base, totalWarga: db.data.warga.length, totalKeluarga: groups().length,
      tunggakan: belum.reduce((a, t) => a + t.nominal, 0), tagihanBelum: belum.length,
      permohonanPending: db.data.permohonan.filter((p) => p.status === 'menunggu').length
    });
  }
  const belum = tagihanScope(req.user).filter((t) => !t.lunas);
  ok(res, {
    ...base, profil: myWarga(req.user) || null,
    tagihanBelum: belum.length, tunggakan: belum.reduce((a, t) => a + t.nominal, 0),
    jatuhTempoDekat: belum.filter((t) => t.jatuhTempo <= Date.now() + 3 * 86400000).length,
    permohonanPending: db.data.permohonan.filter((p) => p.wargaEmail === req.user.email && p.status === 'menunggu').length
  });
}));

// ---------- pembayaran VA & QRIS (Midtrans) ----------
const MID_KEY = () => process.env.MIDTRANS_SERVER_KEY || '';
const MID_BASE = () => (process.env.MIDTRANS_ENV === 'production' ? 'https://api.midtrans.com' : 'https://api.sandbox.midtrans.com');
const BANKS = ['bca', 'bni', 'bri', 'cimb', 'permata'];

async function mid(method, p, body) {
  const r = await fetch(MID_BASE() + p, {
    method,
    headers: {
      Accept: 'application/json', 'Content-Type': 'application/json',
      Authorization: 'Basic ' + Buffer.from(MID_KEY() + ':').toString('base64')
    },
    body: body ? JSON.stringify(body) : undefined
  });
  return r.json().catch(() => ({}));
}
function terapkanStatus(p, status) {
  if (status === 'settlement' || status === 'capture') {
    p.status = 'settlement'; p.paidAt = Date.now();
    const t = db.data.tagihan.find((x) => x.id === p.tagihanId);
    if (t) lunasi(t, p.metode === 'QRIS' ? 'QRIS' : 'Virtual Account', 'Pembayaran Online');
  } else if (status === 'expire') p.status = 'expire';
  else if (['cancel', 'deny', 'failure'].includes(status)) p.status = 'failed';
  db.save();
}
async function segarkan(p) {
  if (p.status !== 'pending' || !MID_KEY()) return p;
  const r = await mid('GET', `/v2/${encodeURIComponent(p.orderId)}/status`);
  if (r.transaction_status) terapkanStatus(p, r.transaction_status);
  return p;
}
const bolehLihat = (u, p) => u.role === 'rt' || p.keluargaKey === myKey(u);

app.post('/api/pembayaran', auth, wrap(async (req, res) => {
  if (!MID_KEY()) return fail(res, 501, 'Pembayaran online belum dikonfigurasi di server (MIDTRANS_SERVER_KEY kosong).');
  const b = req.body || {};
  const t = db.data.tagihan.find((x) => x.id === b.tagihanId);
  if (!t) return fail(res, 404, 'Tagihan tidak ditemukan');
  if (t.lunas) return fail(res, 400, 'Tagihan sudah lunas');
  if (req.user.role !== 'rt' && t.keluargaKey !== myKey(req.user)) return fail(res, 403, 'Ini bukan tagihan Anda');
  const metode = b.metode === 'QRIS' ? 'QRIS' : 'VA';
  const bank = BANKS.includes(b.bank) ? b.bank : 'bca';
  const ada = db.data.pembayaran.find((p) => p.tagihanId === t.id && p.metode === metode && p.status === 'pending' && (!p.expiredAt || p.expiredAt > Date.now()) && (metode === 'QRIS' || p.bank === bank));
  if (ada) return ok(res, ada);
  const orderId = 'KAS-' + Date.now().toString(36).toUpperCase() + '-' + crypto.randomBytes(3).toString('hex').toUpperCase();
  const body = {
    payment_type: metode === 'QRIS' ? 'qris' : 'bank_transfer',
    transaction_details: { order_id: orderId, gross_amount: t.nominal },
    customer_details: { first_name: String(t.wargaNama).slice(0, 50), email: t.wargaEmail || undefined },
    item_details: [{ id: String(t.jenisId).slice(0, 50), price: t.nominal, quantity: 1, name: ('Iuran ' + t.jenisNama).slice(0, 50) }]
  };
  if (metode === 'QRIS') body.qris = { acquirer: 'gopay' }; else body.bank_transfer = { bank };
  const r = await mid('POST', '/v2/charge', body);
  if (!['200', '201'].includes(String(r.status_code))) {
    return fail(res, 502, 'Penyedia pembayaran menolak: ' + (r.status_message || 'tidak diketahui'));
  }
  const va = (r.va_numbers && r.va_numbers[0] && r.va_numbers[0].va_number) || r.permata_va_number || '';
  const qr = (r.actions || []).find((a) => a.name === 'generate-qr-code');
  const p = {
    id: uuid(), orderId, tagihanId: t.id, keluargaKey: t.keluargaKey, wargaNama: t.wargaNama,
    jenisNama: t.jenisNama, periode: t.periode, metode, bank: metode === 'VA' ? bank : '',
    amount: t.nominal, status: 'pending', vaNumber: va, qrUrl: qr ? qr.url : '', qrString: r.qr_string || '',
    createdAt: Date.now(), paidAt: 0,
    expiredAt: r.expiry_time ? Date.parse(String(r.expiry_time).replace(' ', 'T') + '+07:00') || 0 : 0
  };
  db.data.pembayaran.push(p); db.save(); ok(res, p);
}));

app.get('/api/pembayaran', auth, wrap((req, res) => {
  const l = db.data.pembayaran.filter((p) => bolehLihat(req.user, p)).sort((a, b) => b.createdAt - a.createdAt);
  ok(res, l);
}));
app.get('/api/pembayaran/:id', auth, wrap(async (req, res) => {
  const p = db.data.pembayaran.find((x) => x.id === req.params.id);
  if (!p) return fail(res, 404, 'Pembayaran tidak ditemukan');
  if (!bolehLihat(req.user, p)) return fail(res, 403, 'Bukan pembayaran Anda');
  try { await segarkan(p); } catch (e) { console.error(e); }
  ok(res, p);
}));
// Webhook Midtrans (butuh URL publik, mis. ngrok). Tanpa itu, status dicek lewat endpoint di atas.
app.post('/api/pembayaran/notifikasi', wrap((req, res) => {
  const n = req.body || {};
  if (!MID_KEY()) return fail(res, 501, 'Belum dikonfigurasi');
  const sig = crypto.createHash('sha512').update(String(n.order_id) + String(n.status_code) + String(n.gross_amount) + MID_KEY()).digest('hex');
  if (sig !== n.signature_key) return fail(res, 403, 'Signature tidak valid');
  const p = db.data.pembayaran.find((x) => x.orderId === n.order_id);
  if (p) terapkanStatus(p, n.transaction_status);
  res.status(200).send('ok');
}));

// ---------- penutup ----------
app.use('/api', (req, res) => fail(res, 404, 'Endpoint tidak ditemukan'));
app.use((err, req, res, next) => {
  console.error(err);
  fail(res, err.status || 500, err.type === 'entity.too.large' ? 'Data terlalu besar' : 'Permintaan tidak valid');
});

app.listen(PORT, '0.0.0.0', () => {
  console.log('KasRTRW backend berjalan di http://localhost:' + PORT);
  console.log('Pembayaran VA/QRIS: ' + (MID_KEY() ? 'AKTIF (' + (process.env.MIDTRANS_ENV || 'sandbox') + ')' : 'belum dikonfigurasi'));
});
