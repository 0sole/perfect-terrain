# Perfect Terrain

> **English** | [Türkçe](#türkçe) | [Русский](#русский)

![Perfect Terrain Create World Studio](docs/images/ui-topdown.jpg)

## English

Ever spent 45 minutes creating 17 different Minecraft worlds just to get one decent valley with a river that doesn't look like a dried-up ditch? Yeah, same.

**Perfect Terrain** adds a native **`Terrain`** tab right next to **`World`** on the *Create New World* screen so you can actually *see* and *shape* your Overworld before hitting Play — no datapack JSON headaches, no custom texture bloat, 100% pure code.

### What it actually does
- **Live HD Preview (640×400):** Watch your world change as you drag sliders — Top-Down map (with mountain shadows, biomes & draggable Spawn Pin), 1:1 Side Cross-Section, Underground Ores & Caves, and a rotatable **3D Diorama**.
- **True-Scale Steve + Linked 3D Camera:** Drag a 1.85-block-tall Steve anywhere on the Top-Down map, then click **3D View** to inspect that exact spot up close — so you know whether that "cute hill" is actually a 140-block Everest.
- **Draggable Custom Spawn (Optional):** Grab the emerald Spawn Pin on the map to lock your exact starting spot, or turn **Custom Spawn OFF** to keep the map preview-only and let Minecraft pick automatically.
- **Full Control + One-Click Randomizer:** Tune oceans, islands, meandering rivers, valley widths, mountain height/steepness, sea level, temperature, forests, caves, ores, toggle individual biomes ON/OFF (even modded ones like Biomes O' Plenty & Terralith!), or hit **Randomize All Settings** for a surprise world.
- **Absurd Mode:** Removes the guardrails. Want 300% mountains, 400% mega-caverns, or a **Full Cave World** where the sky is literally stone? Go wild. *(We take zero responsibility for your fall damage.)*
- **Presets & Share Codes:** 12 built-in presets, custom named saves, real random seed roller with undo (`<`), and one-click `PT3:` share codes.
- **Safe & Vanilla-Friendly:** Saves settings per world (`perfectterrain.json`), never touches existing vanilla saves, Nether, or End. Supports 10 languages out of the box.

| 🧊 3D Cutaway Diorama | 📐 1:1 Side Cross-Section |
| :---: | :---: |
| ![3D View](docs/images/ui-3d.jpg) | ![Side Section](docs/images/ui-side.jpg) |

| 💎 Underground Ores & Caves | 🌿 Biome Filter (Modded Biomes Supported!) | 💾 Presets & Share Codes |
| :---: | :---: | :---: |
| ![Ores & Caves](docs/images/ui-ores.jpg) | ![Biomes Tab](docs/images/ui-biomes.jpg) | ![Presets Tab](docs/images/ui-presets.jpg) |

### Building (NeoForge 1.21.1 / 26.2)
```powershell
cd neoforge-1.21.1
.\gradlew.bat build
```
*(Dev-only mods in `localRuntime` are strictly for testing and are never bundled into the release JAR.)*

---

## Türkçe

Güzel bir ova + nehir + dağ manzarası bulmak için 15 tane dünya açıp hepsinde okyanus ortasında doğmaktan bıktıysan hoş geldin — biz de bıktık.

**Perfect Terrain**, *Yeni Dünya Oluştur* ekranında **`Dünya`** sekmesinin hemen yanına sade, vanilla uyumlu bir **`Arazi`** sekmesi ekler. Ayarları kaydırdığın anda dünyanın nasıl çıkacağını canlı görürsün. Sıfır ekstra doku paketi, %100 saf kod.

### Kısaca ne yapar?
- **Canlı 640×400 HD Önizleme:** Gölgeli kuş bakışı harita, 1:1 gerçek oranlı Yandan Kesit, Yeraltı Maden & Mağara görünümü ve 360° dönen **3B Diorama**.
- **Gerçek Boyutlu Steve + 3B Senkronizasyonu:** 1.85 blokluk Steve'i üstten haritada nereye bırakırsan **3B Önizleme** direkt o noktaya odaklanır — "şuraya küçük bir ev yaparım" dediğin tepenin aslında 140 blokluk uçurum olduğunu dünyayı açmadan fark et.
- **Sürüklenebilir Özel Doğuş (Spawn) Pini:** Haritadaki yeşil Spawn pinini istediğin vadiye/adaya sürükleyip bırakabilirsin. **Özel Doğuş** ayarı açıksa tam seçtiğin noktada doğarsın; kapalıysa sağdaki çıktı sadece ön izleme olarak kalır.
- **Tam Kontrol + Rastgele Dünya:** Deniz, ada, kıvrımlı nehir, vadi genişliği, dağ yüksekliği/dikliği, deniz seviyesi, iklim, mağara, maden ve tek tek biyom açma/kapama (Biomes O' Plenty & Terralith gibi biyom modları dahil!) — veya tek tıkla **Tüm Ayarları Rastgele Yap**.
- **Absürt Mod:** Tüm frenleri söker. %300 dağlar, %400 dev mağaralar veya gökyüzü olmayan **Tamamen Mağara Dünyası** mı istiyorsun? Buyur. *(Düşme hasarından mod yapımcısı sorumlu değildir.)*
- **Şablonlar & Paylaşım Kodu:** 12 hazır şablon, kendi ayarlarını isimle kaydetme, rastgele seed deneme (`Yeni Seed` + geri alma `<`) ve arkadaşınla paylaşmak için `PT3:` kodu.
- **Temiz & Güvenli:** Her dünyanın ayarı kendi klasörüne (`perfectterrain.json`) kaydedilir; eski vanilla dünyalarına, Nether'a ve End'e dokunmaz. Oyun diline göre otomatik 10 dilde çalışır.

---

## Русский

Надоело создавать по 20 миров подряд, чтобы найти нормальную долину с рекой, а не очередную лужу посреди тайги? Понимаем.

**Perfect Terrain** добавляет аккуратную ванильную вкладку **`Ландшафт`** прямо рядом с **`Мир`** при создании мира. Крутишь ползунки — и сразу видишь, что реально сгенерируется, ещё до нажатия кнопки «Создать». Никаких лишних текстур, 100% чистый код для NeoForge.

### Что умеет мод
- **Живой HD-просмотр (640×400):** Карта сверху с тенями гор и меткой спавна, разрез 1:1, слой руд и пещер, плюс вращаемая **3D-диорама**.
- **Стив в реальном масштабе + синхронизация 3D:** Перетащи Стива (1.85 блока) в любую точку карты сверху, нажми **3D** — и сразу увидишь именно это место вблизи.
- **Перетаскиваемый спавн (по желанию):** Перетяни зелёную метку спавна прямо на карте в любимую долину или выключи **Свой спавн**, чтобы карта оставалась просто предпросмотром.
- **Полная настройка + кнопка «Случайные настройки»:** Океаны, острова, извилистые реки, ширина долин, высота и крутизна гор, уровень моря, климат, пещеры, руды и фильтр биомов (включая модовые биомы!).
- **Абсурдный режим:** Снимает все ограничения — горы до 300%, огромные пещеры до 400% и **Полностью пещерный мир**. *(За разбитые колени при падении с 280-го блока мы ответственности не несём.)*
- **Пресеты и коды:** 12 встроенных пресетов, сохранение своих настроек, быстрая смена сида с историей и короткий код `PT3:` для друзей.
- **Безопасно для ваниллы:** Настройки хранятся отдельно в папке каждого мира (`perfectterrain.json`), не ломают старые миры, Незер и Энд. Поддерживает 10 языков.

---

MIT License — see [LICENSE](LICENSE).
