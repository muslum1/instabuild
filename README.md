# InstaBuild (Fabric, Minecraft 26.3)

İndirdiğin yapı dosyalarını, gerekli bloklar envanterindeyse tek tıkla dünyaya kurar.

## Kullanım

- **B** → InstaBuild menüsü (yapı seç, döndür, ayna, yükseklik, vb.)
- **G** → Seçili yapıyı baktığın bloğun yanına/üstüne kur (yapı o noktaya ortalanır)
- Yapı dosyalarını menü açıkken pencereye **sürükle-bırak** yapabilirsin, ya da `.minecraft/structures/` klasörüne elle atabilirsin
- Desteklenen formatlar: `.litematic` (Litematica), `.schem` (WorldEdit/Sponge), `.nbt` (vanilla structure)
- Survival'da yapı için gereken tüm bloklar ana envanterinde olmalı; eksik varsa hiçbir şey kurulmaz ve sohbette eksikler listelenir.
- "Malzeme listesi" düğmesi yapının tüm malzemelerini ve sende ne kadar olduğunu sohbete yazar.

## Derleme

Gerekenler: JDK 25 (Gradle 9.6 ile).

1. Projeyi IntelliJ IDEA ile aç (Gradle projesi olarak içe aktarır).
2. Gradle penceresinden `Tasks > build > build` çalıştır.
3. `build/libs/instabuild-1.0.0.jar` dosyasını, Fabric API ile birlikte `.minecraft/mods` klasörüne at.

Komut satırından: `gradle wrapper` (bir kez) → `./gradlew build`

Gradle yapılandırması hata verirse en güvenilir yol: https://fabricmc.net/develop/template adresinden 26.3 şablonu üretip
`src/` klasörünün içeriğini bu projedekiyle değiştirmek.

## Sınırlar (v1)

- Sadece tek oyunculu dünyada (ve oyunu LAN'a açan sahibi için) çalışır
- Sandık içi eşyalar, tabela yazıları gibi block entity verisi aktarılmaz
- Eski `.schematic` (MCEdit) formatı desteklenmez
- Su/lav/ateş gibi item'ı olmayan bloklar survival'da atlanır
- Yerleştirme mevcut blokların üstüne yazar
