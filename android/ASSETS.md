# Windward environment assets

## 360° places

The 360° panoramic environments are Poly Haven HDRIs, released under CC0.
They were downloaded as 2K Radiance HDR files and converted to 2048×1024
JPEG textures for the OpenGL renderer.

- `env_rooftop.jpg` — “Homecoming Center Rooftop” by Dario Barresi.
  https://polyhaven.com/a/homecoming_center_rooftop
- `env_coast.jpg` — “Hotel Rooftop Balcony”, photography by Dimitrios Savva,
  processing by Jarod Guest.
  https://polyhaven.com/a/hotel_rooftop_balcony
- `env_dusk.jpg` — “Joburg Central Sunset”, photography by Dimitrios Savva,
  processing by Greg Zaal.
  https://polyhaven.com/a/sunset_jhbcentral

## Indian rooftops

Windward draws its own sky, clouds, sun, moon, stars and rain over these
photos, so each photo has a small sky mask (`loc_*_sky.png`) made with
`android/tools/LocationTool.java`. The Jaipur, Jodhpur and Varanasi photos
were cropped and resized to fit a 2048 pixel texture, and in the app their
sky is masked out and replaced.

- `old_delhi.jpg` — original generated Old Delhi rooftop backdrop made for
  LazyPie. Its mask is `loc_delhi_sky.png`.
- `loc_jaipur.jpg` and `loc_jaipur_sky.png` — adapted from
  “Over The Rooftops 7 (102559715).jpeg” by Alexandre Ultré, imported from
  500px, licensed CC BY-SA 3.0
  (https://creativecommons.org/licenses/by-sa/3.0/).
  https://commons.wikimedia.org/wiki/File:Over_The_Rooftops_7_(102559715).jpeg
- `loc_jodhpur.jpg` and `loc_jodhpur_sky.png` — adapted from
  “20191210 Widok z dachu w Dźodhpurze 1556 8059.jpg” by Jakub Hałun, own work,
  licensed CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/).
  https://commons.wikimedia.org/wiki/File:20191210_Widok_z_dachu_w_D%C5%BAodhpurze_1556_8059.jpg
- `loc_varanasi.jpg` and `loc_varanasi_sky.png` — adapted from
  “RTW2009-0757Varanasi (4307938421).jpg” by plusgood, licensed CC BY 2.0
  (https://creativecommons.org/licenses/by/2.0/).
  https://commons.wikimedia.org/wiki/File:RTW2009-0757Varanasi_(4307938421).jpg

The adapted Jaipur and Jodhpur images and their masks are shared under the
same CC BY-SA license as their originals. The adapted Varanasi image and
mask are shared under CC BY 2.0. These licenses cover only those image
files, not the app's code.

The rooftop flyers, kites, lanterns and sounds are drawn or synthesized by
the app's own code. No reference-game assets, code, logos, or map data are used.
