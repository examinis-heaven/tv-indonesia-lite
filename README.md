# TVKu — Simple Kotlin Android TV App

Aplikasi TV Indonesia super ringan untuk Android TV (Kotlin + Media3 ExoPlayer).

- **Langsung fullscreen** memutar saluran terakhir saat dibuka.
- **`CH+` / `CH-` / `↑` / `↓`**: ganti channel persis seperti TV lama.
- **Tombol angka `0–9`**: lompat langsung ke nomor channel.
- **`OK` / `Enter` / `Menu`**: daftar channel simpel.
- **Auto-update data** dari GitHub Release (`channels.json`):
  `https://github.com/examinis-heaven/tv-indonesia-lite/releases/latest/download/channels.json`

## Cara update daftar saluran kapan saja

Edit `data/channels.json`, lalu publish release baru:

```powershell
gh release create v1.0.1 data\channels.json --title "Channels v1.0.1" --notes "Update saluran"
```

TVKu otomatis mengambil file terbaru saat dibuka berikutnya (dengan cache lokal sebagai fallback).
