/* Sudah diisi untuk proyek Firebase "kotarintisan".
   Firebase Console > Project settings > General > Your apps > SDK setup and configuration > Config.
   Nilai ini memang boleh terlihat publik. Yang menjaga datamu adalah aturan di database.rules.json. */
window.KOTA_FIREBASE = {
  apiKey: "AIzaSyCi0lZKdlDDxBU1Qz_26gcYDbmeR8PO07g",
  authDomain: "kotarintisan.firebaseapp.com",
  databaseURL: "https://kotarintisan-default-rtdb.asia-southeast1.firebasedatabase.app",
  projectId: "kotarintisan",
  appId: "1:82583509472:web:54631849647518e381f385"
};

/* Isi koin (top up). Simpan gambar QRIS tokomu di folder ini dengan nama qris.png.
   paket: [harga dalam rupiah, jumlah koin]. wa: nomor WhatsApp untuk kirim bukti, boleh dikosongkan.
   Sekarang server hanya dipakai kalau situs dibuka dengan ?uji di belakang alamatnya. Kalau uji selesai, isi langsung alamatnya.
   server: alamat server isi koin otomatis (https://....workers.dev). Kosong = kamu setujui manual di Kasir.
   Kalau server terisi, qris dan wa tidak dipakai, dan paketnya mengikuti server. */
window.KOTA_TOPUP = {
  server: /[?&]uji\b/.test(location.search) ? "https://rintis-koin.lostfrogman9.workers.dev" : "",
  qris: "qris.png",
  wa:"6285182293414",
  paket: [[5000, 500], [10000, 1200], [20000, 2600], [50000, 7000], [100000, 15000], [200000, 32000], [500000, 85000]]
};

/* Video di dalam game: film di bioskop dan tayangan di televisi. */
window.KOTA_FILMS = []; /* kosong = film "Balapan Senja" bawaan game */
window.KOTA_TV = "trailer.mp4";

/* Server penerima laporan pemain. Kosongkan untuk menyembunyikan tombol Laporkan. */
window.KOTA_LAPOR = "https://rintis-koin.lostfrogman9.workers.dev";

/* Tautan komunitas di Menu > Komunitas. Kosongkan untuk menyembunyikan tombolnya. */
window.KOTA_KOMUNITAS = {
  discord: "https://discord.gg/xfXM3K6",
  wa: "https://chat.whatsapp.com/DwCdZn1MzN2IFCYBWKM7ui"
};
