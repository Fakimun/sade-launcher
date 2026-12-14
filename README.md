# Sade Launcher

**[Türkçe](#türkçe) · [English](#english)**

![Sade ana ekranı / Sade home screen](ekran-goruntuleri/ana-ekran.png)

| Sahne / Stage | Tüm uygulamalar / All apps |
|---|---|
| ![Sahne görünümü](ekran-goruntuleri/sahne.png) | ![Tüm uygulamalar](ekran-goruntuleri/tum-uygulamalar.png) |

## Türkçe

Android TV kutuları için hafif, reklamsız ana ekran. Yaklaşık 45 KB'tır; hiçbir dış kütüphane kullanmaz ve internet izni istemez.

### Neler yapar?

- **Dok:** sık kullandığınız uygulamalar altta tek sırada durur. İlk açılışta yüklü uygulamalarınızla kendiliğinden dolar.
- **Önizleme:** seçili uygulamanın görseli ve kısa açıklaması; arka plan uygulamanın rengini alır.
- **Tüm uygulamalar:** OK ile açılır, uzun basınca doka eklenir veya doktan çıkarılır.
- **Kendi arka planınız:** cihazdaki veya USB bellekteki bir fotoğrafı seçebilirsiniz.
- **Boşta saat:** bir dakika dokunulmazsa arayüz söner, büyük saat kalır. Herhangi bir tuş geri getirir.
- **Türkçe ve İngilizce:** cihazın dili Türkçeyse Türkçe, değilse İngilizce açılır.
- **Zayıf cihazlarda hafif mod:** belleği az olan kutularda sürekli animasyonlar kendiliğinden kapanır.

### Kurulum

1. [Sürümler](../../releases/latest) sayfasından APK dosyasını indirip TV'ye kurun.
2. Kumandada **Ana ekran** tuşuna basın, çıkan listeden **Sade**'yi ve **Her zaman**'ı seçin.
3. Liste çıkmazsa Ayarlar'daki varsayılan uygulamalar bölümünden seçin veya bilgisayardan:

```bash
adb shell cmd package set-home-activity tr.sade.launcher/.MainActivity
```

Bazı kutularda üreticinin ana ekranı önceliklidir ve bu seçimi geçersiz kılabilir. **Eski ana ekranı kapatmadan önce Sade'nin düzgün açıldığından emin olun.** Vazgeçerseniz Sade'yi kaldırmanız yeterlidir; kutu eski ana ekranına döner.

Gereken: Android 5.0 veya üstü. Hiremco Matador Pro (Android 11) üzerinde denendi.

### Kullanım

| Tuş | Ne yapar? |
|---|---|
| ◀ ▶ | Dokta gezinir |
| OK | Uygulamayı açar |
| OK'ye uzun basma | Sola/sağa taşı, doktan çıkar, uygulama bilgisi |
| ▲ | Tüm uygulamalar, Arka plan, Ayarlar |

**İsteğe bağlı önizleme görselleri:** cihazda `Sade/previews/` klasörüne `paket.adı.jpg` adıyla (örneğin `org.videolan.vlc.jpg`, 1280×720) bir görsel koyarsanız Sade onu gösterir. Görsel yoksa uygulamanın kendi afişi kullanılır. Sade'nin bu klasörü okuyabilmesi için bir kez Arka plan'ı açıp fotoğraf iznini verin.

### İzinler

Yalnızca depolama okuma izni ister; o da siz **Arka plan**'ı açtığınızda. Sade internete bağlanmaz ve veri toplamaz.

### Bilinen sınırlar

- Uygulama açıklamaları yalnızca birkaç yaygın uygulama için yazılıdır.

### Derleme

JDK 17 ve Android SDK gerekir; Gradle kullanılmaz:

```bash
cd kaynak
bash derle.sh
```

`kaynak/keystore.properties` yoksa APK yeni oluşturulan bir deneme anahtarıyla imzalanır.

## English

A light, ad-free home screen for Android TV boxes. About 45 KB, with no third-party libraries and no internet permission.

### Features

- **Dock:** your favorite apps in one row at the bottom. It fills itself with your installed apps on first launch.
- **Preview:** artwork and a short description of the selected app; the background takes on the app's colors.
- **All apps:** OK opens an app; a long press adds it to or removes it from the dock.
- **Your own background:** pick a photo from the device or a USB drive.
- **Idle clock:** after a minute without input the interface fades and a large clock stays. Any key brings it back.
- **English and Turkish:** Turkish on devices set to Turkish, English everywhere else.
- **Light mode on weak devices:** continuous animations turn off automatically on low-memory boxes.

### Install

1. Download the APK from [Releases](../../releases/latest) and install it on the TV.
2. Press **Home** on the remote, choose **Sade**, then **Always**.
3. If no list appears, choose it under default apps in Settings, or run the `adb` command [above](#kurulum).

On some boxes the manufacturer's launcher has priority and may override your choice. **Make sure Sade opens properly before you disable the old launcher.** To go back, uninstall Sade.

Requires Android 5.0+. Tested on Hiremco Matador Pro (Android 11).

### Permissions

Sade only asks to read storage, and only when you open **Background**. It does not connect to the internet or collect data.

### Known limits

- Descriptions exist for a handful of common apps only.

### Build

Requires JDK 17 and the Android SDK, no Gradle: `cd kaynak && bash derle.sh`. Without `kaynak/keystore.properties` the APK is signed with a newly created test key.

## Lisans / License

[GPL-3.0](LICENSE). Ekran görüntülerindeki uygulama adları ve simgeleri sahiplerine aittir. / App names and icons in the screenshots belong to their owners.
