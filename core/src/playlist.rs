//! Pembaca M3U. Semua teks kanal disimpan dalam satu buffer supaya hemat memori.
use std::collections::HashMap;
use std::io::{self, BufRead};

#[derive(Clone, Copy, Default)]
struct Span {
    start: u32,
    len: u32,
}

struct Channel {
    name: Span,
    url: Span,
    user_agent: Span,
    referer: Span,
    group: u32,
}

#[derive(Default)]
pub struct Playlist {
    text: String,
    channels: Vec<Channel>,
    pub groups: Vec<String>,
}

#[derive(Debug, PartialEq)]
pub struct Item<'a> {
    pub name: &'a str,
    pub group: &'a str,
    pub url: &'a str,
    pub user_agent: &'a str,
    pub referer: &'a str,
}

/// Info dari baris `#...` yang menunggu baris URL-nya.
#[derive(Default)]
struct Pending {
    name: String,
    group: String,
    user_agent: String,
    referer: String,
}

impl Playlist {
    pub fn parse(mut input: impl BufRead) -> io::Result<Playlist> {
        let mut list = Playlist::default();
        let mut group_ids: HashMap<String, u32> = HashMap::new();
        let mut pending = Pending::default();
        let mut raw = Vec::new();
        loop {
            raw.clear();
            if input.read_until(b'\n', &mut raw)? == 0 {
                break;
            }
            let line = String::from_utf8_lossy(&raw);
            let line = line.trim_start_matches('\u{feff}').trim();
            if let Some(info) = strip_prefix_ci(line, "#EXTINF:") {
                let (attrs, name) = split_name(info);
                pending.name = name.trim().to_string();
                if pending.name.is_empty() {
                    pending.name = attr(attrs, "tvg-name").unwrap_or("").to_string();
                }
                if let Some(g) = attr(attrs, "group-title") {
                    pending.group = g.trim().to_string();
                }
            } else if let Some(g) = strip_prefix_ci(line, "#EXTGRP:") {
                pending.group = g.trim().to_string();
            } else if let Some(opt) = strip_prefix_ci(line, "#EXTVLCOPT:") {
                if let Some((key, value)) = opt.split_once('=') {
                    pending.set_header(key, value);
                }
            } else if !line.is_empty() && !line.starts_with('#') {
                let mut p = std::mem::take(&mut pending);
                let (url, options) = line.split_once('|').unwrap_or((line, ""));
                for (key, value) in options.split('&').filter_map(|o| o.split_once('=')) {
                    p.set_header(key, value);
                }
                if is_stream_url(url) {
                    list.push(p, url.trim(), &mut group_ids)?;
                }
            }
        }
        list.text.shrink_to_fit();
        list.channels.shrink_to_fit();
        Ok(list)
    }

    fn push(&mut self, p: Pending, url: &str, ids: &mut HashMap<String, u32>) -> io::Result<()> {
        let group_name = if p.group.is_empty() { "Lainnya".to_string() } else { p.group };
        let group = match ids.get(&group_name) {
            Some(id) => *id,
            None => {
                let id = self.groups.len() as u32;
                self.groups.push(group_name.clone());
                ids.insert(group_name, id);
                id
            }
        };
        let name = if p.name.is_empty() { url } else { &p.name };
        let channel = Channel {
            name: self.store(name)?,
            url: self.store(url)?,
            user_agent: self.store(&p.user_agent)?,
            referer: self.store(&p.referer)?,
            group,
        };
        self.channels.push(channel);
        Ok(())
    }

    fn store(&mut self, s: &str) -> io::Result<Span> {
        if self.text.len() + s.len() > u32::MAX as usize {
            return Err(io::Error::new(io::ErrorKind::InvalidData, "playlist terlalu besar"));
        }
        let span = Span { start: self.text.len() as u32, len: s.len() as u32 };
        self.text.push_str(s);
        Ok(span)
    }

    fn str(&self, s: Span) -> &str {
        &self.text[s.start as usize..(s.start + s.len) as usize]
    }

    pub fn len(&self) -> usize {
        self.channels.len()
    }

    pub fn is_empty(&self) -> bool {
        self.channels.is_empty()
    }

    pub fn item(&self, index: usize) -> Option<Item<'_>> {
        let c = self.channels.get(index)?;
        Some(Item {
            name: self.str(c.name),
            group: &self.groups[c.group as usize],
            url: self.str(c.url),
            user_agent: self.str(c.user_agent),
            referer: self.str(c.referer),
        })
    }

    /// Indeks kanal yang cocok. `group` None = semua grup; setiap kata `query` harus ada di nama.
    pub fn filter(&self, group: Option<&str>, query: &str, keep: impl Fn(&str) -> bool) -> Vec<u32> {
        let group = match group {
            Some(g) => match self.groups.iter().position(|x| x == g) {
                Some(i) => Some(i as u32),
                None => return Vec::new(),
            },
            None => None,
        };
        let query = query.to_lowercase();
        let words: Vec<&str> = query.split_whitespace().collect();
        let mut lower = String::new();
        let mut out = Vec::new();
        for (i, c) in self.channels.iter().enumerate() {
            if group.is_some_and(|g| g != c.group) {
                continue;
            }
            if !words.is_empty() {
                let name = self.str(c.name);
                lower.clear();
                if name.is_ascii() {
                    lower.push_str(name);
                    lower.make_ascii_lowercase();
                } else {
                    lower.push_str(&name.to_lowercase());
                }
                if !words.iter().all(|w| lower.contains(w)) {
                    continue;
                }
            }
            if keep(self.str(c.url)) {
                out.push(i as u32);
            }
        }
        out
    }
}

impl Pending {
    fn set_header(&mut self, key: &str, value: &str) {
        let value = value.trim().trim_matches('"').to_string();
        match key.trim().to_ascii_lowercase().as_str() {
            "http-user-agent" | "user-agent" => self.user_agent = value,
            "http-referrer" | "http-referer" | "referer" | "referrer" => self.referer = value,
            _ => {}
        }
    }
}

fn is_stream_url(url: &str) -> bool {
    ["http://", "https://"].iter().any(|p| strip_prefix_ci(url, p).is_some())
}

fn strip_prefix_ci<'a>(s: &'a str, prefix: &str) -> Option<&'a str> {
    let head = s.get(..prefix.len())?;
    head.eq_ignore_ascii_case(prefix).then(|| &s[prefix.len()..])
}

/// Pisahkan atribut dan nama pada koma pertama di luar tanda kutip.
fn split_name(info: &str) -> (&str, &str) {
    let mut quoted = false;
    for (i, b) in info.bytes().enumerate() {
        match b {
            b'"' => quoted = !quoted,
            b',' if !quoted => return (&info[..i], &info[i + 1..]),
            _ => {}
        }
    }
    // Tanda kutip tidak seimbang: pakai koma terakhir.
    info.rsplit_once(',').unwrap_or((info, ""))
}

fn attr<'a>(attrs: &'a str, key: &str) -> Option<&'a str> {
    let mut from = 0;
    while let Some(pos) = attrs[from..].find(key) {
        let start = from + pos;
        let end = start + key.len();
        let boundary = start == 0 || attrs.as_bytes()[start - 1].is_ascii_whitespace();
        if boundary {
            if let Some(rest) = attrs[end..].strip_prefix("=\"") {
                return rest.find('"').map(|q| &rest[..q]);
            }
        }
        from = end;
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;

    const SAMPLE: &str = "\u{feff}#EXTM3U\r\n\
#EXTINF:-1 tvg-id=\"a\" group-title=\"Berita, Lokal\",Kanal Satu HD\r\n\
https://contoh.id/1.m3u8\r\n\
#EXTINF:-1 tvg-name=\"Kanal Dua\" group-title=\"Olahraga\",\n\
#EXTVLCOPT:http-user-agent=UA/1.0\n\
#EXTVLCOPT:http-referrer=https://ref.id/\n\
http://contoh.id/2.ts\n\
#EXTINF:-1,Télé Énergie\n\
#EXTGRP:Musik\n\
http://contoh.id/3|User-Agent=X&Referer=http://r/\n\
file:///data/rahasia\n\
http://contoh.id/tanpa-info\n";

    fn list() -> Playlist {
        Playlist::parse(SAMPLE.as_bytes()).unwrap()
    }

    #[test]
    fn parses_names_groups_and_headers() {
        let l = list();
        assert_eq!(l.len(), 4);
        let a = l.item(0).unwrap();
        assert_eq!((a.name, a.group, a.url), ("Kanal Satu HD", "Berita, Lokal", "https://contoh.id/1.m3u8"));
        let b = l.item(1).unwrap();
        assert_eq!((b.name, b.user_agent, b.referer), ("Kanal Dua", "UA/1.0", "https://ref.id/"));
        let c = l.item(2).unwrap();
        assert_eq!((c.group, c.url, c.user_agent, c.referer), ("Musik", "http://contoh.id/3", "X", "http://r/"));
        let d = l.item(3).unwrap();
        assert_eq!((d.name, d.group, d.user_agent), ("http://contoh.id/tanpa-info", "Lainnya", ""));
        assert!(l.item(4).is_none());
    }

    #[test]
    fn filters() {
        let l = list();
        let all = |_: &str| true;
        assert_eq!(l.filter(None, "", all), [0, 1, 2, 3]);
        assert_eq!(l.filter(None, "hd KANAL", all), [0]);
        assert_eq!(l.filter(None, "énergie", all), [2]);
        assert_eq!(l.filter(Some("Olahraga"), "", all), [1]);
        assert!(l.filter(Some("Tidak ada"), "", all).is_empty());
        assert_eq!(l.filter(None, "", |u| u.ends_with(".ts")), [1]);
    }

    #[test]
    fn survives_bad_input() {
        assert!(Playlist::parse(&b"<html>404</html>"[..]).unwrap().is_empty());
        assert!(Playlist::parse(&b""[..]).unwrap().is_empty());
        let l = Playlist::parse(&b"#EXTINF:-1 group-title=\"Rusak,Nama \xff\nhttp://x/1\n"[..]).unwrap();
        assert_eq!(l.item(0).unwrap().name, "Nama \u{fffd}");
    }
}
