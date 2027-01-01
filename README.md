# Durability Guard

Minecraft 26.3 (Fabric) için istemci modu. İtemlerin kırılmadan önce seni uyarır ve belirlediğin sınırda kazmayı, vurmayı ve kullanmayı durdurur.

![Koruma sekmesi](ekran-goruntuleri/koruma.png)

## Kurulum

1. [Releases](../../releases/latest) sayfasından `durability-guard-1.0.0.jar` dosyasını indir.
2. Fabric API ile birlikte `mods` klasörüne at.

Gerekenler: Minecraft 26.3, Fabric Loader 0.20 veya üstü, Fabric API, Java 25.

## Tuşlar

| Tuş | İş |
| --- | --- |
| U | Menüyü açar |
| I | Korumayı açar, kapatır |
| X (basılı tut) | Kilidi geçici olarak yok sayar |

## Özellikler

- **Sınır:** puan (varsayılan 100) ya da yüzde. Toplam ömrü sınırdan kısa itemlerde %20 kullanılır.
- **Kapsam:** tüm itemler ya da sadece seçtiklerin. İteme özel sınır ve muafiyet verilebilir.
- **Engelleme:** kazma, vurma ve sağ tık ayrı ayrı açılıp kapanır. Dayanıklılık harcamayan işler (sandık açmak gibi) serbesttir.
- **Uyarı:** kart, kırmızı ekran kenarı, ses, hotbar kilidi, canlı gösterge ve erken uyarı. Zırh ve elytra için yalnızca uyarı verilir.
- **Yedeğe geç:** kilitlenen alet yerine hotbar'daki sağlam alete geçer (varsayılan kapalı).

![Durum sekmesi](ekran-goruntuleri/durum.png)

## Derleme

```
./gradlew build
```

Oyun içi test: `./gradlew runClientGameTest`
