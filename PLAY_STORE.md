# CRATE — Google Play Listing

Store copy for **CRATE 1.0** on Android (package `com.inkcreative.crate`), in English, Turkish and
Spanish. It follows the iOS listing (`APP_STORE.md` in the iOS project), reworded for Android: file
managers instead of the Files app, Quick Share instead of AirDrop, "Open with CRATE", no permissions.
Paste each block into Play Console as it is. Character counts are in brackets; Play Console's limit
follows the slash.

Google Play has no keyword field: search uses the title, the short description and the full
description, so the formats and common search words (unzip, unrar, extract, password) appear in
running text instead. Play's metadata policy also rules out "best", "#1", "free", emoji and repeated
keywords in the title and short description; none are used.

---

## 1. Store settings and App content (shared by all languages)

### Store settings

| Field            | Value                                    |
| ---------------- | ---------------------------------------- |
| App category     | Tools                                    |
| Tags             | Pick up to five in *Store settings → Tags* that describe archive and file tools |
| Contact email    | `ink.app.dev@gmail.com`                  |
| Website          | `https://yahyagonder.com/`               |
| Privacy policy   | `https://yahyagonder.com/#privacy`       |

### App content

| Section                 | Answer |
| ----------------------- | ------ |
| Privacy policy          | `https://yahyagonder.com/#privacy` — see *Before publishing*: publish the updated policy first. |
| Ads                     | **No**, the app doesn't contain ads. |
| App access              | **All functionality is available without special access.** No account, no sign-in. |
| Content rating (IARC)   | Category *All other app types* (utility). Answer **No** to every question: no violence, no user-generated content, no user interaction, no location sharing, no purchases, no gambling. Expected result: Everyone / PEGI 3 / USK 0. |
| Target audience         | Tick **13–15, 16–17 and 18+**; leave every under-13 group unticked, so the Families policy doesn't apply. "Could your store listing unintentionally appeal to children?" → **No**. |
| News app                | No |
| Government app          | No |
| Financial features      | None |
| Health                  | None |
| Data safety             | See below. |

### Data safety

- "Does your app collect or share any of the required user data types?" → **No.**
  The form then skips the rest, and the listing shows **No data collected** and **No data shared
  with third parties**.
- This matches the build: the app declares no `INTERNET` permission (nor any other user-facing
  permission), has no analytics or crash-reporting SDK, and reaches files only through documents the
  user picks or hands over. The one permission in the merged manifest,
  `com.inkcreative.crate.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, is AndroidX's internal
  app-private permission and isn't shown to users.

### Countries / regions

CRATE encrypts archives with AES-256 through its own bundled code (libarchive with Mbed TLS, LZMA SDK,
UnRAR). Google Play has no export questionnaire, but the same rules apply as on the App Store. To stay
consistent with the iOS decision, leave **France** out of *Production → Countries / regions* until the
ANSSI cryptology declaration is acknowledged, then add it back.

---

## 2. English — en-US (default language)

| Field      | Value                                    |
| ---------- | ---------------------------------------- |
| App name   | `CRATE: Archive Inspector` [24/30]       |

> If the name is taken, use `CRATE: Unzip & Archive Tool` [27/30].

**Short description** [75/80]

```
Open ZIP, 7Z & RAR on your device, preview files and pack private archives.
```

**Full description** [3,004/4,000]

```
CRATE is an archive inspector and packer that never leaves your device. Open an archive to see every file inside it, preview what matters, and extract only what you need. Or stage your own files and seal them into a clean, private archive. No account, no cloud, no internet — CRATE has no way to send your files anywhere.

INSPECT & EXTRACT
• Opens ZIP, 7Z, RAR, TAR, TAR.GZ, TAR.XZ, TAR.BZ2, GZ, XZ and BZ2.
• Unzip and unrar from inside the app, or tap an archive in your file manager, downloads or an email attachment and open it with CRATE.
• See the full file index with real sizes, compression ratio, format, codec and encryption at a glance.
• Filter the index by name and hide system junk such as .DS_Store and __MACOSX with one switch.
• PEEK: preview text files and images straight from the archive. Nothing is written to storage.
• Extract everything, or only the files you select, into any folder you choose, then open that folder in your file manager with one tap.
• Unlock password-protected ZIP, 7Z and RAR archives — including 7Z and RAR archives whose file list is encrypted too.
• Load several archives at once and switch between them.

PACK & SEAL
• Create .ZIP, .7Z and .TAR.GZ archives from files and whole folders.
• Four compression levels, from STORE to ULTRA, with an output-size estimate before you seal.
• AES-256 password protection for ZIP and 7Z. You type the password twice, so a typo can't lock you out of your own archive.
• Strip macOS junk: .DS_Store files and __MACOSX folders never make it into the archive.
• Scrub metadata: reset timestamps and owners so the archive says nothing about your device.
• Every sealed archive is read back and its checksums verified before CRATE calls it done.
• Share a sealed archive straight from the console with Quick Share, email, a messaging app or any other app.

PRIVATE BY DESIGN
• Zero telemetry, zero analytics, zero ads.
• No account and no sign-in.
• No internet access: CRATE doesn't even ask for the permission. Archives are read, decoded and written on this device only.
• No storage permission either: CRATE only sees the files and folders you pick.
• Passwords stay in memory while you work and are never saved or sent anywhere.

BUILT LIKE A PIECE OF HARDWARE
A mechanical, monospaced interface with tactile haptics, an operation console that shows every step as it happens, and two themes: the bright Studio and the dark Silent Stage. Made for phones, foldables and tablets.

ABOUT RAR
RAR archives are read and extracted with RARLAB's UnRAR. Its license forbids re-creating the RAR compressor, so CRATE opens and extracts RAR files but never creates them.

CRATE is available in English, Turkish and Spanish.

Open-source components: libarchive (BSD 2-Clause), PLzmaSDK (MIT, LZMA SDK public domain), UnRAR (UnRAR license), XZ Utils (0BSD), bzip2, Mbed TLS (Apache 2.0), JetBrains Mono (SIL OFL 1.1) and Material Symbols (Apache 2.0). Full license texts are in the app.

Made by Yahya Gönder — INK.CREATIVE STUDIO.
```

**Release notes** (version 1.0) [261/500]

```
CRATE comes to Android. Inspect, peek at and extract ZIP, 7Z, RAR, TAR, GZ, XZ and BZ2 archives, unlock password-protected ones, and pack clean, AES-256-protected ZIP and 7Z or TAR.GZ archives. Everything happens on your device: no account, no ads, no internet.
```

---

## 3. Turkish — tr-TR

In Play Console, add **Turkish – tr-TR** under *Store presence → Main store listing → Manage
translations → Add your own translations*, then paste the blocks below. The copy uses the app's
Turkish labels (GÖZ AT, SESSİZ SAHNE, İNCELE & ÇIKAR, PAKETLE & MÜHÜRLE) and the formal *siz*, like
the iOS listing.

| Field      | Value                                    |
| ---------- | ---------------------------------------- |
| App name   | `CRATE: Arşiv İnceleyici` [23/30]        |

**Kısa açıklama** [80/80]

```
ZIP, 7Z ve RAR'ı cihazınızda açın, dosyalara göz atın, gizli arşivler oluşturun.
```

**Tam açıklama** [3,287/4,000]

```
CRATE, cihazınızdan hiç çıkmayan bir arşiv inceleyici ve paketleyicidir. Bir arşivi açın, içindeki her dosyayı görün, önemli olanlara göz atın ve yalnızca ihtiyacınız olanı çıkarın. Ya da kendi dosyalarınızı hazırlayıp temiz ve gizli bir arşive mühürleyin. Hesap yok, bulut yok, internet yok — CRATE'in dosyalarınızı bir yere gönderme imkânı bile yok.

İNCELE & ÇIKAR
• ZIP, 7Z, RAR, TAR, TAR.GZ, TAR.XZ, TAR.BZ2, GZ, XZ ve BZ2 dosyalarını açar.
• ZIP ve RAR açmak için uygulamayı kullanın ya da dosya yöneticinizde, İndirilenler'de veya bir e-posta ekinde bir arşive dokunup CRATE ile açın.
• Tüm dosya listesini gerçek boyutları, sıkıştırma oranı, format, codec ve şifreleme bilgisiyle tek bakışta görün.
• Listeyi ada göre filtreleyin; .DS_Store ve __MACOSX gibi sistem artıklarını tek dokunuşla gizleyin.
• GÖZ AT: Metin dosyalarını ve görselleri doğrudan arşivin içinden önizleyin. Depolamaya hiçbir şey yazılmaz.
• Her şeyi ya da yalnızca seçtiğiniz dosyaları istediğiniz klasöre çıkarın, ardından o klasörü tek dokunuşla dosya yöneticinizde açın.
• Parola korumalı ZIP, 7Z ve RAR arşivlerinin kilidini açın — dosya listesi de şifrelenmiş 7Z ve RAR arşivleri dahil.
• Birden fazla arşivi aynı anda yükleyin ve aralarında geçiş yapın.

PAKETLE & MÜHÜRLE
• Dosyalardan ve klasörlerin tamamından .ZIP, .7Z ve .TAR.GZ arşivleri oluşturun.
• STORE'dan ULTRA'ya dört sıkıştırma seviyesi; mühürlemeden önce tahmini çıktı boyutunu görün.
• ZIP ve 7Z için AES-256 parola koruması. Parolayı iki kez girersiniz; böylece bir yazım hatası sizi kendi arşivinizin dışında bırakamaz.
• macOS artıklarını temizleyin: .DS_Store dosyaları ve __MACOSX klasörleri arşive asla girmez.
• Meta verileri temizleyin: Zaman damgalarını ve sahiplik bilgilerini sıfırlayın, arşiv cihazınız hakkında hiçbir şey söylemesin.
• Mühürlenen her arşiv baştan sona yeniden okunur ve sağlama toplamları doğrulanır; CRATE işi ancak bundan sonra tamam sayar.
• Mühürlenen arşivi doğrudan konsoldan Quick Share, e-posta, bir mesajlaşma uygulaması ya da istediğiniz başka bir uygulamayla paylaşın.

GİZLİLİK ESASTIR
• Sıfır telemetri, sıfır analiz, sıfır reklam.
• Hesap ve oturum açma yok.
• İnternet erişimi yok: CRATE bu izni istemez bile. Arşivler yalnızca bu cihazda okunur, çözülür ve yazılır.
• Depolama izni de yok: CRATE yalnızca seçtiğiniz dosya ve klasörleri görür.
• Parolalar yalnızca siz çalışırken bellekte tutulur; hiçbir yere kaydedilmez ve gönderilmez.

BİR DONANIM GİBİ TASARLANDI
Mekanik, eş aralıklı yazı tipli bir arayüz, dokunsal titreşimler, her adımı anında gösteren bir işlem konsolu ve iki tema: aydınlık tema ve karanlık Sessiz Sahne. Telefonlar, katlanabilir cihazlar ve tabletler için tasarlandı.

RAR HAKKINDA
RAR arşivleri RARLAB'in UnRAR'ı ile okunur ve çıkarılır. UnRAR lisansı RAR sıkıştırıcısının yeniden oluşturulmasını yasaklar; bu yüzden CRATE RAR dosyalarını açar ve çıkarır, ama asla oluşturmaz.

CRATE Türkçe, İngilizce ve İspanyolca kullanılabilir.

Açık kaynak bileşenler: libarchive (BSD 2-Clause), PLzmaSDK (MIT, LZMA SDK kamu malı), UnRAR (UnRAR lisansı), XZ Utils (0BSD), bzip2, Mbed TLS (Apache 2.0), JetBrains Mono (SIL OFL 1.1) ve Material Symbols (Apache 2.0). Lisans metinlerinin tamamı uygulamanın içindedir.

Yahya Gönder — INK.CREATIVE STUDIO tarafından geliştirildi.
```

**Sürüm notları** (sürüm 1.0) [289/500]

```
CRATE artık Android'de. ZIP, 7Z, RAR, TAR, GZ, XZ ve BZ2 arşivlerini inceleyin, içlerine göz atın ve çıkarın; parola korumalı arşivlerin kilidini açın; temiz, AES-256 korumalı ZIP ve 7Z ya da TAR.GZ arşivleri oluşturun. Her şey cihazınızda gerçekleşir: hesap yok, reklam yok, internet yok.
```

---

## 4. Spanish — es-419, es-ES and es-US

Google Play keeps Spanish as three separate languages, and a user only sees the one that matches
their language setting: **es-419** (Latin America), **es-ES** (Spain) and **es-US** (United States).
Adding only one leaves the others on English, so add all three and paste the same text into each. It
is written in neutral Spanish (no *vosotros*, *ordenador*, *móvil* or *fichero*), with the informal
*tú*, and it uses the app's Spanish labels (VISTAZO, ESCENA SILENCIOSA, INSPECCIONAR Y EXTRAER,
EMPAQUETAR Y SELLAR), like the iOS listing.

| Field      | Value                                    |
| ---------- | ---------------------------------------- |
| App name   | `CRATE: Descomprimir archivos` [28/30]   |

> If the name is taken, use `CRATE: Inspector de archivos` [28/30].

**Descripción breve** [79/80]

```
Abre ZIP, 7Z y RAR en tu dispositivo, previsualízalos y crea archivos privados.
```

**Descripción completa** [3,375/4,000]

```
CRATE es un inspector y compresor de archivos que nunca sale de tu dispositivo. Abre un archivo comprimido para ver todo lo que contiene, previsualiza lo que importa y extrae solo lo que necesitas. O prepara tus propios archivos y séllalos en un archivo comprimido limpio y privado. Sin cuenta, sin nube, sin internet: CRATE no tiene forma de enviar tus archivos a ninguna parte.

INSPECCIONAR Y EXTRAER
• Abre ZIP, 7Z, RAR, TAR, TAR.GZ, TAR.XZ, TAR.BZ2, GZ, XZ y BZ2.
• Descomprime ZIP y RAR desde la app, o toca un archivo comprimido en tu gestor de archivos, en Descargas o en un adjunto de correo y ábrelo con CRATE.
• Consulta el índice completo de un vistazo: tamaños reales, tasa de compresión, formato, códec y cifrado.
• Filtra el índice por nombre y oculta con un toque los restos del sistema como .DS_Store y __MACOSX.
• VISTAZO: previsualiza textos e imágenes directamente desde el archivo comprimido. No se escribe nada en el almacenamiento.
• Extrae todo, o solo los archivos que selecciones, en la carpeta que elijas, y ábrela después en tu gestor de archivos con un toque.
• Desbloquea archivos ZIP, 7Z y RAR protegidos con contraseña, incluidos los 7Z y RAR que también cifran su lista de archivos.
• Carga varios archivos comprimidos a la vez y cambia entre ellos.

EMPAQUETAR Y SELLAR
• Crea archivos .ZIP, .7Z y .TAR.GZ a partir de archivos y carpetas completas.
• Cuatro niveles de compresión, de STORE a ULTRA, con una estimación del tamaño final antes de sellar.
• Protección con contraseña AES-256 para ZIP y 7Z. La escribes dos veces, así un error al teclearla no te deja fuera de tu propio archivo.
• Elimina los restos de macOS: los archivos .DS_Store y las carpetas __MACOSX nunca entran en el archivo comprimido.
• Borra los metadatos: restablece fechas y propietarios para que el archivo no revele nada sobre tu dispositivo.
• Cada archivo sellado se vuelve a leer de principio a fin y se verifican sus sumas de comprobación antes de darlo por terminado.
• Comparte el archivo sellado directamente desde la consola con Quick Share, el correo, una app de mensajería o cualquier otra app.

PRIVADO POR DISEÑO
• Cero telemetría, cero analíticas, cero anuncios.
• Sin cuenta y sin inicio de sesión.
• Sin acceso a internet: CRATE ni siquiera pide ese permiso. Los archivos se leen, se decodifican y se escriben solo en este dispositivo.
• Tampoco pide permiso de almacenamiento: CRATE solo ve los archivos y carpetas que eliges.
• Las contraseñas permanecen en la memoria mientras trabajas y nunca se guardan ni se envían.

DISEÑADO COMO UN APARATO
Una interfaz mecánica con tipografía monoespaciada, respuesta háptica, una consola de operaciones que muestra cada paso en tiempo real y dos temas: el claro y el oscuro Escena Silenciosa. Pensado para teléfonos, plegables y tabletas.

SOBRE RAR
Los archivos RAR se leen y extraen con UnRAR de RARLAB. Su licencia prohíbe recrear el compresor RAR, por eso CRATE abre y extrae archivos RAR, pero nunca los crea.

CRATE está disponible en español, inglés y turco.

Componentes de código abierto: libarchive (BSD 2-Clause), PLzmaSDK (MIT, LZMA SDK de dominio público), UnRAR (licencia UnRAR), XZ Utils (0BSD), bzip2, Mbed TLS (Apache 2.0), JetBrains Mono (SIL OFL 1.1) y Material Symbols (Apache 2.0). Los textos completos de las licencias están en la app.

Creado por Yahya Gönder — INK.CREATIVE STUDIO.
```

**Notas de la versión** (versión 1.0) [274/500]

```
CRATE llega a Android. Inspecciona, previsualiza y extrae archivos ZIP, 7Z, RAR, TAR, GZ, XZ y BZ2, desbloquea los que tienen contraseña y crea archivos ZIP y 7Z limpios protegidos con AES-256, o TAR.GZ. Todo ocurre en tu dispositivo: sin cuenta, sin anuncios, sin internet.
```

---

## 5. Graphics

| Asset             | Requirement | What to use |
| ----------------- | ----------- | ----------- |
| App icon          | 512 × 512, 32-bit PNG | `store/icon-512.png` (the iOS light icon, scaled). Play applies its own mask. |
| Feature graphic   | 1024 × 500, JPEG or 24-bit PNG (no transparency) | The open-crate mark on the `#ECEAE2` background with the `CRATE` wordmark; keep text clear of the outer edges. |
| Phone screenshots | 2–8, 9:16 or 16:9, each side 320–3840 px | Take them at 1080 × 2400. |
| 7" tablet         | Up to 8 | Needed for CRATE to be featured as a tablet app. |
| 10" tablet        | Up to 8 | Same; the unfolded Pixel Fold layout works as a reference. |

Play shows screenshots without captions, so put the caption into the image. Use the same order and
captions as on iOS, translated for each language, with the device set to that language:

| # | Screen | English | Türkçe | Español |
| - | ------ | ------- | ------ | ------- |
| 1 | INSPECT: telemetry card and file index | See inside before you unpack. | Açmadan önce içine bakın. | Mira dentro antes de descomprimir. |
| 2 | PEEK sheet on a text or image file | Preview without extracting. | Çıkarmadan önizleyin. | Previsualiza sin extraer. |
| 3 | Password sheet on an encrypted 7Z | Unlock ZIP, 7Z and RAR. | ZIP, 7Z ve RAR'ın kilidini açın. | Desbloquea ZIP, 7Z y RAR. |
| 4 | PACK: staging queue, format and level cards | Pack clean archives. | Temiz arşivler paketleyin. | Crea archivos limpios. |
| 5 | Console after a seal, SHOW IN FILES and SHARE | Verified, then one tap away. | Doğrulandı, bir dokunuş uzağınızda. | Verificado y a un toque. |
| 6 | Silent Stage (dark) theme | Zero telemetry. Zero internet. | Sıfır telemetri. Sıfır internet. | Cero telemetría. Cero internet. |

---

## 6. Before publishing

- **Privacy policy:** `PRIVACY_POLICY.md` in the iOS project now covers Android (effective
  14 November 2026). Publish it to `https://yahyagonder.com/#privacy` before submitting: Play
  reviewers check that the live policy covers the app.
- **Upload an App Bundle, not an APK:** `./gradlew :app:bundleRelease` writes
  `app/build/outputs/bundle/release/app-release.aab`. Enroll in Play App Signing and sign the
  bundle with your own upload key (the release build type has no signing config yet).
- **Already met:** target API 37, R8 on for release builds, and 64-bit native libraries aligned for
  16 KB page sizes (arm64-v8a and x86_64).
- **Version:** `versionCode 1`, `versionName "1.0"`. Every later upload needs a higher
  `versionCode`.
