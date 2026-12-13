'use strict';
// Penyimpanan sederhana berbasis file JSON (tanpa modul native, aman di Windows).
const fs = require('fs');
const path = require('path');

const FILE = path.join(__dirname, 'data', 'db.json');
const EMPTY = () => ({
  users: [], warga: [], jenis: [], tagihan: [],
  transaksi: [], pengumuman: [], permohonan: [], pembayaran: []
});

let data = EMPTY();

function save() {
  fs.mkdirSync(path.dirname(FILE), { recursive: true });
  const tmp = FILE + '.tmp';
  fs.writeFileSync(tmp, JSON.stringify(data));
  fs.renameSync(tmp, FILE);
}

function load() {
  try {
    data = Object.assign(EMPTY(), JSON.parse(fs.readFileSync(FILE, 'utf8')));
  } catch (e) {
    data = EMPTY();
    save();
  }
}

load();
module.exports = { get data() { return data; }, save };
