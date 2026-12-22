use std::{fmt::Write, time::Instant};
fn main() {
    let mut s = String::from("#EXTM3U\n");
    for i in 0..100_000 {
        let _ = write!(s, "#EXTINF:-1 tvg-id=\"id{i}\" tvg-logo=\"https://contoh.id/logo/{i}.png\" group-title=\"Grup {}\",Kanal Nomor {i} HD\nhttps://contoh.id/live/{i}.m3u8\n", i % 200);
    }
    let t = Instant::now();
    let l = ringantv::playlist::Playlist::parse(s.as_bytes()).unwrap();
    println!("{} kanal, {:.1} MB, dimuat {:?}", l.len(), s.len() as f64 / 1e6, t.elapsed());
    let t = Instant::now();
    let n = l.filter(None, "nomor 99", |_| true).len();
    println!("cari: {n} hasil, {:?}", t.elapsed());
}
