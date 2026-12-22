//! Inti RinganTV: daftar kanal, pencarian, dan favorit.
mod android;
pub mod playlist;

use playlist::{Item, Playlist};
use std::collections::HashSet;
use std::fs::{self, File};
use std::io::{self, BufReader, Write};
use std::path::{Path, PathBuf};

/// Baca playlist dan favorit dari disk. Terpisah dari `App` supaya tampilan tidak menunggu.
pub fn read(playlist: &Path, favorites: &Path) -> io::Result<(Playlist, HashSet<String>)> {
    let list = Playlist::parse(BufReader::with_capacity(1 << 16, File::open(playlist)?))?;
    let favorites = match fs::read_to_string(favorites) {
        Ok(text) => text.lines().map(str::to_string).collect(),
        Err(e) if e.kind() == io::ErrorKind::NotFound => HashSet::new(),
        Err(e) => return Err(e),
    };
    Ok((list, favorites))
}

#[derive(Default)]
pub struct App {
    list: Playlist,
    view: Vec<u32>,
    favorites: HashSet<String>,
    favorites_path: PathBuf,
}

impl App {
    /// Pakai playlist yang sudah dibaca `read`. Kalau kosong, daftar lama dibiarkan dan hasilnya 0.
    pub fn install(&mut self, (list, favorites): (Playlist, HashSet<String>), path: &Path) -> usize {
        if list.is_empty() {
            return 0;
        }
        self.list = list;
        self.favorites = favorites;
        self.favorites_path = path.to_path_buf();
        self.query(None, "", false)
    }

    pub fn count(&self) -> usize {
        self.list.len()
    }

    pub fn groups(&self) -> &[String] {
        &self.list.groups
    }

    /// Saring daftar; hasilnya dibaca lewat `item`.
    pub fn query(&mut self, group: Option<&str>, text: &str, only_favorites: bool) -> usize {
        let favorites = &self.favorites;
        self.view = self.list.filter(group, text, |url| !only_favorites || favorites.contains(url));
        self.view.len()
    }

    pub fn item(&self, position: usize) -> Option<(Item<'_>, bool)> {
        let item = self.list.item(*self.view.get(position)? as usize)?;
        let favorite = self.favorites.contains(item.url);
        Some((item, favorite))
    }

    pub fn toggle_favorite(&mut self, position: usize) -> io::Result<bool> {
        let Some((item, was_favorite)) = self.item(position) else { return Ok(false) };
        let url = item.url.to_string();
        if was_favorite {
            self.favorites.remove(&url);
        } else {
            self.favorites.insert(url);
        }
        self.save_favorites()?;
        Ok(!was_favorite)
    }

    fn save_favorites(&self) -> io::Result<()> {
        let tmp = self.favorites_path.with_extension("tmp");
        let mut file = io::BufWriter::new(File::create(&tmp)?);
        for url in &self.favorites {
            writeln!(file, "{url}")?;
        }
        file.into_inner().map_err(|e| e.into_error())?.sync_all()?;
        fs::rename(tmp, &self.favorites_path)
    }
}
