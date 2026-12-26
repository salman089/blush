package com.blushstudio.draw.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * English and Turkish. All screens write their text in English; every piece of text goes through [t], which swaps in the Turkish
 * version when she has picked Türkçe. [lang] is Compose state, so changing it redraws everything at once.
 */
object I18n {
    var lang by mutableStateOf("en") // "en" or "tr"

    val isTr: Boolean get() = lang == "tr"
    val locale: Locale get() = if (isTr) Locale("tr", "TR") else Locale.ENGLISH

    fun defaultFor(systemLanguage: String) = if (systemLanguage == "tr") "tr" else "en"

    private val untitled = Regex("^Untitled (\\d+)( copy)?$")
    private val layer = Regex("^Layer (\\d+)$")

    fun t(s: String): String {
        if (lang != "tr" || s.isEmpty()) return s
        TR[s]?.let { return it }
        untitled.matchEntire(s)?.let { return "Adsız " + it.groupValues[1] + (if (it.groupValues[2].isNotEmpty()) " kopya" else "") }
        layer.matchEntire(s)?.let { return "Katman " + it.groupValues[1] }
        return s
    }

    /** A sentence with numbers or names in it: the pattern is translated, then filled in. */
    fun f(pattern: String, vararg args: Any): String = String.format(locale, t(pattern), *args)

    /** "1 day" / "N days": picks the pattern by count (Turkish uses the same pattern for both). */
    fun n(count: Int, one: String, other: String): String = f(if (count == 1) one else other, count)

    fun upper(s: String) = t(s).uppercase(locale)

    /** Monday first. */
    fun weekdays(): List<String> = if (isTr) listOf("P", "S", "Ç", "P", "C", "C", "P") else listOf("M", "T", "W", "T", "F", "S", "S")

    private val TR: Map<String, String> = mapOf(
        // daily prompts
        "A bakery window" to "Bir pastane vitrini", "A bow for your hair" to "Saçın için bir fiyonk", "A bunch of balloons" to "Bir deste balon",
        "A butterfly garden" to "Kelebek bahçesi", "A cake with candles" to "Mumlu bir pasta", "A cozy cup of tea" to "Sıcacık bir fincan çay",
        "A cup of hot chocolate" to "Bir fincan sıcak çikolata", "A cute ghost" to "Sevimli bir hayalet", "A dreamy sky" to "Hayal gibi bir gökyüzü",
        "A fairy door" to "Bir peri kapısı", "A girl with big earrings" to "Büyük küpeli bir kız", "A heart made of flowers" to "Çiçeklerden bir kalp",
        "A lighthouse" to "Bir deniz feneri", "A little mermaid" to "Küçük bir deniz kızı", "A magical forest" to "Büyülü bir orman",
        "A mirror portrait" to "Simetrik bir portre", "A pair of fancy shoes" to "Bir çift şık ayakkabı", "A rabbit in a meadow" to "Çayırda bir tavşan",
        "A rainy window" to "Yağmurlu bir pencere", "A secret garden" to "Gizli bir bahçe", "A sleepy bear" to "Uykulu bir ayı",
        "A sleepy cat" to "Uykulu bir kedi", "A sleepy fox" to "Uykulu bir tilki", "A star-shaped cookie" to "Yıldız şeklinde bir kurabiye",
        "A strawberry with a face" to "Yüzü olan bir çilek", "A summer picnic" to "Yaz pikniği", "A sunset by the sea" to "Deniz kenarında gün batımı",
        "A symmetrical butterfly" to "Simetrik bir kelebek", "A tiny house in the woods" to "Ormanda minik bir ev", "A wild hairstyle" to "Çılgın bir saç modeli",
        "Clouds shaped like animals" to "Hayvan şeklindeki bulutlar", "Hands holding something" to "Bir şey tutan eller", "Moon and stars" to "Ay ve yıldızlar",
        "Something purple" to "Mor bir şey", "Something that makes you smile" to "Seni gülümseten bir şey", "Two birds on a branch" to "Dalda iki kuş",
        "Your dream bedroom" to "Hayalindeki yatak odası", "Your favorite flower" to "En sevdiğin çiçek", "Your favorite outfit" to "En sevdiğin kıyafet",
        "Your favorite snack" to "En sevdiğin atıştırmalık",
        // navigation and headings
        "Home" to "Ana sayfa", "Gallery" to "Galeri", "Activity" to "Etkinlik", "Profile" to "Profil", "New canvas" to "Yeni tuval",
        "Ready to draw?" to "Çizmeye hazır mısın?", "Good morning" to "Günaydın", "Good afternoon" to "İyi öğleden sonralar", "Good evening" to "İyi akşamlar",
        "TODAY'S DOODLE" to "BUGÜNÜN ÇİZİMİ", "Start today's doodle" to "Bugünün çizimini başlat", "Start" to "Başla", "Done for today. Lovely." to "Bugünlük tamam. Harika.",
        "Draw something to start a streak" to "Seri başlatmak için bir şey çiz", "STREAK" to "SERİ", "day streak" to "günlük seri",
        "Start a canvas" to "Bir tuval başlat", "Wallpaper" to "Duvar kâğıdı", "Square" to "Kare", "Story 9:16" to "Hikâye 9:16", "Sticker sheet" to "Çıkartma seti", "A4" to "A4",
        "Recent" to "Son çizimler", "RECENT" to "SON", "See all" to "Tümünü gör", "No drawings yet" to "Henüz çizim yok",
        "Tap to start your first one. It saves by itself." to "İlkini başlatmak için dokun. Kendiliğinden kaydedilir.", "Start your first drawing" to "İlk çizimini başlat",
        "Hold the Mirror button to open face and radial guides." to "Yüz ve dairesel kılavuzlar için Ayna düğmesini basılı tut.",
        "Notifications" to "Bildirimler", "All" to "Tümü", "Favorites" to "Favoriler", "Tall" to "Uzun", "Search" to "Ara", "Search your drawings" to "Çizimlerde ara",
        "Nothing matches. Try another filter." to "Eşleşen bir şey yok. Başka bir filtre dene.",
        // project menu and gallery actions
        "Watch time-lapse" to "Hızlandırılmış videoyu izle", "Add to favorites" to "Favorilere ekle", "Remove from favorites" to "Favorilerden çıkar",
        "Rename" to "Yeniden adlandır", "Make a copy" to "Kopyasını oluştur", "Delete" to "Sil", "Save name" to "Adı kaydet", "Keep it" to "Vazgeç", "Cancel" to "İptal", "Save" to "Kaydet",
        "This deletes the drawing and its time-lapse for good. It can't be undone." to "Bu işlem çizimi ve hızlandırılmış videosunu kalıcı olarak siler. Geri alınamaz.",
        // time-lapse
        "Time-lapse" to "Hızlandırılmış video", "Play" to "Oynat", "Pause" to "Duraklat", "Replay" to "Tekrar oynat", "Position" to "Konum", "Close" to "Kapat", "Loading…" to "Yükleniyor…",
        "Save video" to "Videoyu kaydet", "Share video" to "Videoyu paylaş", "Share time-lapse" to "Hızlandırılmış videoyu paylaş",
        "Nothing recorded yet. Draw something and it shows up here." to "Henüz kayıt yok. Bir şey çiz, burada görünsün.",
        "Video is ready: tap Share" to "Video hazır: Paylaş'a dokun", "Couldn't make the video on this phone" to "Video bu telefonda hazırlanamadı",
        // activity and profile
        "Badges" to "Rozetler", "First doodle" to "İlk çizim", "Draw on any day" to "Herhangi bir gün çiz", "3-day streak" to "3 günlük seri", "Draw 3 days in a row" to "Art arda 3 gün çiz",
        "Week of art" to "Sanat haftası", "Draw 7 days in a row" to "Art arda 7 gün çiz", "10 drawings" to "10 çizim", "Fill your gallery" to "Galerini doldur",
        "Month of art" to "Sanat ayı", "Draw 30 days in a row" to "Art arda 30 gün çiz", "Unlocked" to "Açıldı", "Drawings" to "Çizimler", "Day streak" to "Günlük seri",
        "Daily doodle" to "Günlük çizim", "Gentle reminder" to "Nazik hatırlatma", "Daily reminder" to "Günlük hatırlatma",
        "A nudge around 7 pm, only if you haven't drawn yet" to "Henüz çizmediysen akşam 7 civarı nazik bir hatırlatma",
        "Reminders are on" to "Hatırlatmalar açık", "I'll give you a gentle nudge around 7 pm on days you haven't drawn yet." to "Henüz çizmediğin günlerde akşam 7 civarı sana nazikçe hatırlatırım.",
        "Today's doodle is waiting" to "Bugünün çizimi seni bekliyor", "Notifications are off for this app, so I can't remind you" to "Bu uygulama için bildirimler kapalı, bu yüzden hatırlatamam",
        "Tap to add your name" to "Adını eklemek için dokun", "Comfort" to "Konfor", "Left-handed layout" to "Solak düzeni", "Moves the drawing buttons and menus to the left side" to "Çizim düğmelerini ve menüleri sol tarafa taşır",
        "Reduce motion" to "Hareketi azalt", "Fewer bounces and zooms" to "Daha az zıplama ve yakınlaşma",
        "Vibration feedback" to "Titreşim geri bildirimi", "A tiny tick when you tap" to "Dokunduğunda minik bir titreşim", "Help" to "Yardım",
        "Gestures & tips" to "Hareketler ve ipuçları", "Gestures and tips" to "Hareketler ve ipuçları", "Watch the tutorial" to "Eğitimi izle", "Watch the tutorial again" to "Eğitimi tekrar izle",
        "Appearance" to "Görünüm", "Theme" to "Tema", "Light" to "Açık", "Dark" to "Koyu", "Auto" to "Otomatik", "Language" to "Dil",
        // onboarding
        "Skip" to "Atla", "Next" to "İleri", "Let's draw" to "Haydi çizelim", "Welcome to Blush" to "Blush'a hoş geldin",
        "A little drawing book that fits in your hands. Your drawings save by themselves." to "Avucuna sığan küçük bir çizim defteri. Çizimlerin kendiliğinden kaydedilir.",
        "Draw on one side, it appears on the other" to "Bir tarafa çiz, diğer tarafta belirsin",
        "Tap Mirror at the bottom to switch it on. Hold the button to choose other guides: face, radial, quadrant." to "Açmak için alttaki Ayna'ya dokun. Diğer kılavuzlar için düğmeyi basılı tut: yüz, dairesel, dörtlü.",
        "Your fingers know the shortcuts" to "Parmakların kısayolları biliyor",
        "Two fingers tap: undo. Three fingers tap: redo. Four fingers tap: full screen. Pinch and twist to move the page." to "İki parmakla dokun: geri al. Üç parmakla: yinele. Dört parmakla: tam ekran. Sayfayı hareket ettirmek için sıkıştır ve döndür.",
        "What should I call you?" to "Sana nasıl hitap edeyim?", "Your name (optional)" to "Adın (isteğe bağlı)",
        // tips
        "GESTURES" to "HAREKETLER", "GOOD TO KNOW" to "BİLMEKTE FAYDA VAR", "Two-finger tap" to "İki parmakla dokunma", "Undo the last thing you did." to "Yaptığın son şeyi geri al.",
        "Three-finger tap" to "Üç parmakla dokunma", "Redo it." to "Yinele.", "Four-finger tap" to "Dört parmakla dokunma", "Full screen, with only the page. Tap again to come back." to "Yalnızca sayfayla tam ekran. Geri dönmek için tekrar dokun.",
        "Pinch and twist" to "Sıkıştır ve döndür", "Zoom and turn the page with two fingers. \"Fit to screen\" in the … menu brings it back." to "Sayfayı iki parmakla yakınlaştır ve döndür. … menüsündeki \"Sayfayı sığdır\" eski haline getirir.",
        "Hold at the end of a line" to "Çizginin sonunda bekle", "Shape Snap: a wobbly line straightens, a loop becomes a circle." to "Şekil Yakalama: titrek çizgi düzleşir, halka daireye dönüşür.",
        "Pen and fingers" to "Kalem ve parmaklar", "Once your pen touches the screen, fingers only move the page, so your palm never draws." to "Kalemin ekrana değdiğinde parmaklar yalnızca sayfayı hareket ettirir; avucun asla çizmez.",
        "Pen eraser or side button" to "Kalem silgisi veya yan düğme", "Erases while you hold it." to "Basılı tuttuğun sürece siler.",
        "Mirror" to "Ayna", "Mirror off" to "Ayna kapalı", "Tap Mirror to switch it on or off. Hold it for vertical, horizontal, quadrant, radial and face guides. Drag the little handle on the page to move the line." to "Ayna'ya dokunarak aç ya da kapat. Dikey, yatay, dörtlü, dairesel ve yüz kılavuzları için basılı tut. Çizgiyi taşımak için sayfadaki küçük tutamacı sürükle.",
        "Studio button" to "Stüdyo düğmesi", "One button, one popup: brushes, colors, layers, stickers and tools." to "Tek düğme, tek menü: fırçalar, renkler, katmanlar, çıkartmalar ve araçlar.",
        "Stickers and stamps" to "Çıkartmalar ve damgalar", "Tap a sticker to place it, then drag, pinch and turn. Switch on the stamp brush to stamp it along your stroke." to "Yerleştirmek için bir çıkartmaya dokun, sonra sürükle, sıkıştır ve döndür. Çizgin boyunca damgalamak için damga fırçasını aç.",
        "Reference image" to "Referans görsel", "Pick a photo to trace over, or keep it in a corner while you draw. It is never saved into your drawing." to "Üzerinden çizmek için bir fotoğraf seç ya da çizerken köşede tut. Çizimine asla kaydedilmez.",
        "Time-lapse" to "Hızlandırılmış video", "Every drawing records itself. Watch it from the … menu and save it as a video." to "Her çizim kendini kaydeder. … menüsünden izle ve video olarak kaydet.",
        "Export" to "Dışa aktar", "The … menu exports PNG, JPEG, transparent PNG or a layered PSD, and sends to WhatsApp or Instagram." to "… menüsü PNG, JPEG, saydam PNG veya katmanlı PSD olarak dışa aktarır ve WhatsApp ya da Instagram'a gönderir.",
        "Check values" to "Değerleri kontrol et", "In Tools, Check values shows your page in gray so you can judge light and dark." to "Araçlar'da Değerleri kontrol et, açık-koyu tonları değerlendirmen için sayfayı gri gösterir.",
        // drawing screen
        "Back to gallery" to "Galeriye dön", "Undo" to "Geri al", "Redo" to "Yinele", "Actions" to "İşlemler", "Eraser" to "Silgi", "Eraser, on" to "Silgi, açık", "Eraser, off" to "Silgi, kapalı",
        "Studio" to "Stüdyo", "Studio: brushes, color, layers, stickers" to "Stüdyo: fırçalar, renk, katmanlar, çıkartmalar", "Exit full screen" to "Tam ekrandan çık",
        "Tap an area to fill it" to "Doldurmak için bir alana dokun", "Stop filling" to "Doldurmayı bırak", "Draw around what to move" to "Taşımak istediğin yerin çevresini çiz", "Stop lasso" to "Kementi bırak",
        "Stamping: tap or drag" to "Damgalama: dokun veya sürükle", "Stop stamping" to "Damgalamayı bırak", "Drag, pinch and turn" to "Sürükle, sıkıştır ve döndür", "Done" to "Bitti",
        "Adjust this layer" to "Bu katmanı ayarla", "Reset" to "Sıfırla", "Hue" to "Ton", "Saturation" to "Doygunluk", "Brightness" to "Parlaklık", "Contrast" to "Kontrast", "Apply" to "Uygula",
        "Add text" to "Metin ekle", "Write something sweet" to "Tatlı bir şey yaz", "Place text" to "Metni yerleştir", "Uses your current color. Move, pinch and turn it on the page." to "Geçerli rengini kullanır. Sayfada taşı, sıkıştır ve döndür.",
        "Serif" to "Serif", "Clean" to "Sade", "Bold" to "Kalın", "Touch the page to pick a color" to "Renk seçmek için sayfaya dokun", "Cancel eyedropper" to "Damlalığı iptal et",
        // drawing guide popup
        "Drawing guide" to "Çizim kılavuzu", "Mirror every stroke" to "Her çizgiyi yansıt", "Off" to "Kapalı", "Vertical" to "Dikey", "Horizontal" to "Yatay", "Quadrant" to "Dörtlü", "Radial" to "Dairesel", "Face guide" to "Yüz kılavuzu",
        "Axis position" to "Eksen konumu", "Center" to "Merkez", "Segments" to "Bölümler", "Fewer segments" to "Daha az bölüm", "More segments" to "Daha fazla bölüm",
        "Draw on one side and the other follows instantly. Drag the dashed line to move the axis." to "Bir tarafa çiz, diğer taraf anında takip eder. Ekseni taşımak için kesik çizgiyi sürükle.",
        // studio tabs
        "Brushes" to "Fırçalar", "Color" to "Renk", "Layers" to "Katmanlar", "Stickers" to "Çıkartmalar", "Tools" to "Araçlar", "33 brushes, 8 sets" to "33 fırça, 8 set",
        "Size" to "Boyut", "Opacity" to "Opaklık", "Stabilize" to "Sabitle", "Current color" to "Geçerli renk", "Lightness" to "Açıklık", "Eyedrop" to "Damlalık", "Eyedropper" to "Damlalık",
        "Eyedropper: pick a color from the page" to "Damlalık: sayfadan renk seç", "Palette from photo" to "Fotoğraftan palet", "Pick photo" to "Fotoğraf seç", "Your photo" to "Fotoğrafın",
        "Strawberry" to "Çilek", "Lavender" to "Lavanta", "Blossom" to "Çiçeklenme", "Add layer" to "Katman ekle", "Blend mode" to "Karışım modu", "Copy" to "Kopyala", "Merge" to "Birleştir",
        "Normal" to "Normal", "Multiply" to "Çarpma", "Screen" to "Ekran", "Add" to "Ekle", "Overlay" to "Bindirme", "Darken" to "Koyulaştır", "Lighten" to "Açıklaştır", "Paper" to "Kâğıt",
        "Tap to switch on or off" to "Açıp kapatmak için dokun", "Paint bucket" to "Boya kovası", "Move layer" to "Katmanı taşı", "Lasso" to "Kement", "Adjust colors" to "Renkleri ayarla",
        "Shape Snap" to "Şekil Yakalama", "Flip canvas" to "Tuvali çevir", "Full screen" to "Tam ekran",
        "Shape Snap: hold still at the end of a line or circle and it straightens. Check values shows the page in gray to judge light and dark." to "Şekil Yakalama: bir çizginin ya da dairenin sonunda sabit kal, düzeltsin. Değerleri kontrol et, açık-koyu tonlar için sayfayı gri gösterir.",
        // stickers
        "Hearts" to "Kalpler", "Bows" to "Fiyonklar", "Stars" to "Yıldızlar", "Flowers" to "Çiçekler", "Stamps" to "Damgalar",
        "Tap a sticker to put it on the page, then move, pinch and turn it." to "Sayfaya koymak için bir çıkartmaya dokun, sonra taşı, sıkıştır ve döndür.",
        "Stamp brush is on: pick a sticker, close this, then tap or drag on the page." to "Damga fırçası açık: bir çıkartma seç, burayı kapat, sonra sayfaya dokun veya sürükle.",
        "Use as stamp brush" to "Damga fırçası olarak kullan", "Stamp brush" to "Damga fırçası", "Insert photo" to "Fotoğraf ekle", "Change reference" to "Referansı değiştir", "Reference" to "Referans",
        "Show reference" to "Referansı göster", "Trace over page" to "Sayfa üzerinde izle", "Small corner" to "Küçük köşe", "Visibility" to "Görünürlük", "Remove reference" to "Referansı kaldır",
        // export
        "EXPORT AS" to "ŞU BİÇİMDE DIŞA AKTAR", "PNG" to "PNG", "JPEG" to "JPEG", "Transparent PNG" to "Saydam PNG", "Layered PSD" to "Katmanlı PSD",
        "Sharp, full size, on the page color." to "Keskin, tam boyut, sayfa renginde.", "Smaller file, on the page color." to "Daha küçük dosya, sayfa renginde.",
        "No page color: only what you drew." to "Sayfa rengi yok: yalnızca çizdiklerin.", "Every layer kept, for Photoshop and Procreate-style apps. Big file." to "Tüm katmanlar korunur; Photoshop ve Procreate gibi uygulamalar için. Büyük dosya.",
        "Share…" to "Paylaş…", "Share as PNG" to "PNG olarak paylaş", "Share drawing" to "Çizimi paylaş", "Save to Photos" to "Fotoğraflara kaydet", "Save to Downloads" to "İndirilenlere kaydet",
        "Send to WhatsApp" to "WhatsApp'a gönder", "Send to Instagram" to "Instagram'a gönder", "Switch to left-handed layout" to "Solak düzenine geç", "Switch to right-handed layout" to "Sağlak düzenine geç",
        "Fit page to screen" to "Sayfayı ekrana sığdır", "Getting your picture ready…" to "Resmin hazırlanıyor…", "Couldn't make the picture" to "Resim hazırlanamadı",
        "WhatsApp isn't installed on this phone" to "WhatsApp bu telefonda yüklü değil", "Instagram isn't installed on this phone" to "Instagram bu telefonda yüklü değil", "Couldn't save the picture" to "Resim kaydedilemedi",
        // brushes
        "Sketching" to "Eskiz", "Inking" to "Mürekkep", "Painting" to "Boyama", "Airbrush" to "Sprey", "Texture" to "Doku", "Calligraphy" to "Kaligrafi", "Markers" to "Markerlar", "Effects" to "Efektler",
        "HB Pencil" to "HB Kurşun Kalem", "6B Pencil" to "6B Kurşun Kalem", "Mechanical Pencil" to "Versatil Kalem", "Soft Sketch" to "Yumuşak Eskiz", "Charcoal" to "Kömür", "Chalk" to "Tebeşir", "Grain" to "Doku", "Stipple" to "Noktalama",
        "Fineliner" to "İnce Uç", "Ink Liner" to "Mürekkep Kalem", "Gel Pen" to "Jel Kalem", "Brush Pen" to "Fırça Kalem", "Rough Ink" to "Pürüzlü Mürekkep", "Even Line" to "Düzgün Çizgi", "Blue Line" to "Mavi Çizgi",
        "Round Brush" to "Yuvarlak Fırça", "Gouache" to "Guaj", "Oil Bristle" to "Yağlı Boya Fırçası", "Flat Acrylic" to "Düz Akrilik", "Watercolor" to "Suluboya", "Wet Blend" to "Islak Karışım",
        "Soft Airbrush" to "Yumuşak Sprey", "Hard Airbrush" to "Sert Sprey", "Spray Paint" to "Sprey Boya", "Soft Pastel" to "Yumuşak Pastel", "Chisel Nib" to "Kesik Uç", "Lettering" to "Harf Çizimi",
        "Felt Marker" to "Keçe Uç Marker", "Alcohol Marker" to "Alkollü Marker", "Highlighter" to "Fosforlu Kalem", "Neon Glow" to "Neon Parıltı", "Light Bloom" to "Işık Hâlesi", "Glow" to "Parıltı", "Sparkle" to "Işıltı",
        "Sketch" to "Eskiz", "Details" to "Detaylar", "Wings" to "Kanatlar", "Eraser size" to "Silgi boyutu", "This screen" to "Bu ekran",
        "Outline from photo" to "Fotoğraftan taslak", "Color a photo" to "Fotoğraf boya", "Colored photo" to "Boyanan fotoğraf",
        "Turn any picture into clean line art, then color it your way." to "Herhangi bir resmi temiz çizgilere dönüştür, sonra istediğin gibi boya.",
        "Move the sliders until the lines look right. You color underneath them, then export in full quality." to "Çizgiler hoşuna gidene kadar kaydırıcıları oynat. Çizgilerin altına boyarsın, sonra tam kalitede dışa aktarırsın.",
        "Making your outline…" to "Taslağın hazırlanıyor…", "Make outline" to "Taslak oluştur", "Detail" to "Detay", "Line thickness" to "Çizgi kalınlığı", "Smoothness" to "Yumuşaklık",
        "That picture could not be opened" to "Bu resim açılamadı", "Outline" to "Taslak", "Fill my screen" to "Ekranımı doldur", "Whole photo" to "Tüm fotoğraf",
        "Hold and slide, like on an iPhone" to "Basılı tut ve kaydır, tıpkı iPhone gibi",
        "Every bar and switch in the app follows your finger: press, slide across the options, and let go on the one you want." to "Uygulamadaki her çubuk ve anahtar parmağını takip eder: bas, seçenekler arasında kaydır ve istediğinde bırak.",
        "Press and hold, then slide your finger across. Lift to choose." to "Basılı tut, sonra parmağını kaydır. Seçmek için kaldır.",
        // sentences with numbers
        "Best: %d day" to "En iyi: %d gün", "Best: %d days" to "En iyi: %d gün", "%d drawing day in all" to "Toplam %d çizim günü", "%d drawing days in all" to "Toplam %d çizim günü",
        "%d of %d" to "%d / %d", "%d day streak. Keep it going!" to "%d günlük seri. Böyle devam!", "%d drawing" to "%d çizim", "%d drawings" to "%d çizim",
        "Drawing since %d" to "%d yılından beri çiziyorsun", "Making your video… %d%%" to "Videon hazırlanıyor… %%%d", "Saved to %s" to "%s konumuna kaydedildi",
        "%d layer" to "%d katman", "%d layers" to "%d katman", "%s? Just a few minutes is enough." to "%s? Birkaç dakika yeter.",
        // 3.0 redesign
        "Save as" to "Farklı kaydet", "Sharp, full size, on a white background." to "Net, tam boyut, beyaz zemin üzerinde.", "Smaller file, on a white background." to "Daha küçük dosya, beyaz zemin üzerinde.",
        "No background: only what you drew." to "Zemin yok: yalnızca çizdiklerin.", "Every layer kept, for Photoshop and similar apps. Big file." to "Tüm katmanlar korunur, Photoshop ve benzeri uygulamalar için. Büyük dosya.", "Fit to screen" to "Ekrana sığdır",
        "Hold it upright" to "Dikey tut", "Turn it sideways" to "Yatay çevir", "Four fingers bring the tools back" to "Dört parmakla araçlar geri gelir",
        "More tools" to "Diğer araçlar", "Daily reminder is off" to "Günlük hatırlatma kapalı",
        "Opening your picture…" to "Resmin açılıyor…", "Black" to "Siyah", "White" to "Beyaz",
        "Light to dark" to "Açıktan koyuya", "Shades of this color" to "Bu rengin tonları", "Shade" to "Ton",
        "Mix your own" to "Kendin karıştır", "Palettes" to "Paletler", "The same colors, darker" to "Aynı renkler, daha koyu",
        "Darker color" to "Koyu renk", "Palette from a photo" to "Fotoğraftan palet", "Recent color" to "Son renk",
        "Recent colors" to "Son renkler", "Nothing to erase on this layer. Pick another in Layers." to "Bu katmanda silinecek bir şey yok. Katmanlar'dan başka birini seç.", "Touch the canvas to pick a color" to "Renk almak için tuvale dokun",
        "Filling…" to "Boyanıyor…", "Finish moving first" to "Önce taşımayı bitir", "This layer is hidden. Show it in Layers to draw." to "Bu katman gizli. Çizmek için Katmanlar'dan göster.",
        "Pick a drawing layer in Layers." to "Katmanlar'dan bir çizim katmanı seç.", "Back" to "Geri", "Mirror is on. Hold for guides" to "Ayna açık. Kılavuzlar için basılı tut",
        "Mirror is off. Hold for guides" to "Ayna kapalı. Kılavuzlar için basılı tut", "More" to "Daha fazla", "Fill" to "Boya",
        "Stop" to "Durdur", "It takes your current color. You can move, pinch and turn it." to "Seçili rengini alır. Taşıyabilir, büyütebilir ve çevirebilirsin.", "Rotate screen" to "Ekranı döndür",
        "Turn daily reminder off" to "Günlük hatırlatmayı kapat", "Turn daily reminder on" to "Günlük hatırlatmayı aç", "New drawing" to "Yeni çizim",
        "Color a photo turns any picture into clean line art you can paint." to "Fotoğraf boya, her resmi boyayabileceğin temiz çizgilere dönüştürür.", "Page" to "Sayfa", "More options" to "Diğer seçenekler",
        "Start your first one. It saves by itself." to "İlkini başlat. Kendiliğinden kaydedilir.", "Start with a size" to "Bir boyutla başla", "All sizes" to "Tüm boyutlar",
        "Today's doodle" to "Bugünün çizimi", "Pages" to "Sayfalar", "Add your name" to "Adını ekle",
        "Screen rotation" to "Ekran yönü", "Portrait" to "Dikey", "Landscape" to "Yatay",
        "Moves the drawing buttons and menus to the other side" to "Çizim düğmelerini ve menüleri diğer tarafa taşır", "Fewer slides and bounces" to "Daha az kayma ve sıçrama", "That is the most layers this paper size can hold." to "Bu kâğıt boyutu en fazla bu kadar katman alır.",
        "Move up" to "Yukarı", "Move down" to "Aşağı", "Show both layers before merging them." to "Birleştirmeden önce iki katmanı da göster.",
        "Deleted a layer by mistake? Undo brings it back." to "Bir katmanı yanlışlıkla mı sildin? Geri al onu getirir.", "Layer opacity" to "Katman opaklığı", "Layer %d" to "Katman %d",
        "copy" to "kopya", "hidden" to "gizli", "White background, always at the bottom" to "Beyaz zemin, her zaman en altta",
        "Hide layer" to "Katmanı gizle", "Show layer" to "Katmanı göster", "Draw on one side and the other follows. Drag the dashed line to move the axis." to "Bir tarafa çiz, diğeri takip etsin. Ekseni taşımak için kesik çizgiyi sürükle.",
        "Your own little studio. Everything you draw saves by itself." to "Sana özel küçük bir stüdyo. Çizdiğin her şey kendiliğinden kaydedilir.", "English" to "English", "Draw one side, get both" to "Bir tarafı çiz, ikisi de hazır",
        "Tap Mirror at the top to switch it on. Hold it to choose other guides: face, radial, quadrant." to "Açmak için üstteki Ayna'ya dokun. Yüz, dairesel ve dörtlü kılavuzlar için basılı tut.", "Every tool has its own settings" to "Her aracın kendi ayarları var", "Eraser and Shapes open their sizes as soon as you tap them. Tap Brush again for brush settings." to "Silgi ve Şekiller dokunur dokunmaz boyutlarını açar. Fırça ayarları için Fırça’ya tekrar dokun.",
        "Only used to say hello. It stays on this device." to "Yalnızca selam vermek için. Bu cihazda kalır.", "Eraser and Shapes open their settings at once: eraser size, shape and style. Tap Brush again for brush size." to "Silgi ve Şekiller ayarlarını hemen açar: silgi boyutu, şekil ve stil. Fırça boyutu için Fırça’ya tekrar dokun.", "Shapes" to "Şekiller",
        "Drag from one corner to the other. Cut out removes that shape from your drawing." to "Bir köşeden diğerine sürükle. Kes, o şekli çiziminden çıkarır.", "Colors" to "Renkler", "Tap the color circle for black, white, every color in light and very dark shades, and a color wheel." to "Siyah, beyaz, her rengin açık ve çok koyu tonları ve renk çarkı için renk dairesine dokun.",
        "Outline stickers have an empty middle for you to color. Tap one to place it, then drag, pinch and turn." to "Çizgi çıkartmaların içi boştur, sen boyarsın. Yerleştirmek için dokun, sonra sürükle, büyüt ve çevir.", "Gestures" to "Hareketler", "Good to know" to "Bilmekte fayda var",
        "That picture is too big to outline. Try a smaller one." to "Bu resim çizgiye dönüştürmek için çok büyük. Daha küçüğünü dene.", "Move the sliders until the lines look right. You color underneath them." to "Çizgiler güzel görünene kadar sürgüleri oynat. Boyaman çizgilerin altında kalır.", "Edge to edge" to "Kenardan kenara",
        "Letter" to "Mektup", "Black and grey" to "Siyah ve gri", "Red" to "Kırmızı",
        "Pink" to "Pembe", "Orange" to "Turuncu", "Yellow" to "Sarı",
        "Green" to "Yeşil", "Teal" to "Turkuaz", "Blue" to "Mavi",
        "Purple" to "Mor", "Brown and skin" to "Kahverengi ve ten", "Untitled" to "Adsız",
        "Layer" to "Katman", "Rectangle" to "Dikdörtgen", "Soft box" to "Yumuşak kutu",
        "Circle" to "Daire", "Triangle" to "Üçgen", "Right triangle" to "Dik üçgen",
        "Diamond" to "Eşkenar dörtgen", "Pentagon" to "Beşgen", "Hexagon" to "Altıgen",
        "Star" to "Yıldız", "Heart" to "Kalp", "Line" to "Çizgi",
        "Arrow" to "Ok", "Filled" to "Dolu", "Cut out" to "Kes",
        "Blush" to "Blush", "Round star" to "Yuvarlak yıldız", "Twinkle" to "Parıltı",
        "Burst" to "Patlama", "Six point" to "Altı köşeli", "Sunshine" to "Güneş",
        "Moon" to "Ay", "Cloud" to "Bulut", "Plump heart" to "Tombul kalp",
        "Two hearts" to "İki kalp", "Bow" to "Fiyonk", "Garden" to "Bahçe",
        "Flower" to "Çiçek", "Daisy" to "Papatya", "Butterfly" to "Kelebek",
        "Leaf" to "Yaprak", "Tulip" to "Lale", "Fun" to "Eğlence",
        "Crown" to "Taç", "Lightning" to "Şimşek", "Speech" to "Konuşma balonu",
        "Drop" to "Damla", "Gem" to "Mücevher", "Cat" to "Kedi",
        "They take your current color." to "Seçili rengini alırlar.", "Outline only" to "Yalnız çizgi", "Filled in" to "İçi dolu",
        "Stamp brush is on: pick a sticker, close this, then tap or drag on the canvas." to "Damga fırçası açık: bir çıkartma seç, burayı kapat, sonra tuvale dokun ya da sürükle.", "Tap a sticker to place it, then move, pinch and turn it." to "Yerleştirmek için bir çıkartmaya dokun, sonra taşı, büyüt ve çevir.", "Repeat one sticker as you drag" to "Sürükledikçe tek çıkartmayı tekrarlar",
        "Clean lines you can color in" to "Boyayabileceğin temiz çizgiler", "A picture to trace or look at" to "Üstünden geçmek ya da bakmak için bir resim", "Trace over it" to "Üstünden çiz",
        "Couldn't open that picture" to "Bu resim açılamadı", "There is nothing to move on this layer." to "Bu katmanda taşınacak bir şey yok.", "Shape Snap: hold still at the end of a line or circle and it straightens." to "Şekil Yakalama: çizgi ya da dairenin sonunda sabit tut, düzelsin.",
        "Check values shows the page in gray, to judge light and dark." to "Ton kontrolü, açık ve koyuyu görmen için sayfayı gri gösterir.", "All brushes" to "Tüm fırçalar", "Drag on the canvas from one corner to the other." to "Tuvalde bir köşeden diğerine sürükle.",
        "Only the edge, in your color." to "Yalnızca kenar, seçili renginde.", "A solid shape in your color." to "Seçili renginde dolu bir şekil.", "Takes this shape away from the current layer." to "Bu şekli seçili katmandan çıkarır.",
        "Line width" to "Çizgi kalınlığı", "Keep proportions" to "Oranları koru", "Perfect squares, circles and straight angles" to "Tam kare, tam daire ve düzgün açılar",
        "Erases only the layer you are on." to "Yalnızca bulunduğun katmanı siler.", "Brush" to "Fırça", "Zoom and move with two fingers. Pages with edges can be turned too. \"Fit to screen\" in the … menu brings it back." to "İki parmakla yakınlaştır ve taşı. Kenarlı sayfalar döndürülebilir. … menüsündeki \"Ekrana sığdır\" geri getirir.",
        // 3.1
        "Select and stretch" to "Seç ve uzat", "Tap a shape to select it" to "Seçmek için bir şekle dokun", "Nothing there. Tap on a line or a filled shape." to "Burada bir şey yok. Bir çizgiye ya da dolu bir şekle dokun.",
        "Drag a side to stretch, a corner to resize" to "Uzatmak için kenarı, boyutlandırmak için köşeyi sürükle", "Stretch, move, lasso, adjust" to "Uzat, taşı, kement, ayarla", "Monoline" to "Tek Kalınlık",
        "Tap a shape to pick it up. Drag a side handle to make it wider or taller, a corner to resize it." to "Bir şekli almak için dokun. Genişletmek ya da uzatmak için kenar tutamacını, boyutlandırmak için köşeyi sürükle.",
        // 3.2
        "Shape pen" to "Şekil kalemi",
        "Bendy line" to "Bükülen çizgi",
        "My shape" to "Kendi şeklim",
        "Geometric" to "Geometrik",
        "Draw a loop and it fills with your color. Tap a shape to change it." to "Bir halka çiz, seçtiğin renkle dolsun. Değiştirmek için şekle dokun.",
        "Draw a line, then pull its dots to bend it." to "Bir çizgi çiz, sonra noktalarından çekerek bük.",
        "Add an outline" to "Kenar çizgisi ekle",
        "Thin ends" to "İnce uçlar",
        "Ready parts" to "Hazır parçalar",
        "Shape it" to "Şekil ver",
        "Shape" to "Şekil",
        "Line color" to "Çizgi rengi",
        "Second color" to "İkinci renk",
        "More colors" to "Daha fazla renk",
        "Both sides" to "İki taraf",
        "Make curve" to "Eğri yap",
        "Make corner" to "Köşe yap",
        "Remove dot" to "Noktayı sil",
        "Just this piece" to "Sadece bu parça",
        "Copy and flip" to "Kopyala ve çevir",
        "Paint inside" to "İçini boya",
        "In front" to "Öne al",
        "Behind" to "Arkaya al",
        "Flatten" to "Boyaya çevir",
        "Drag to move. Drag a dot to reshape. Tap the line to add a dot." to "Taşımak için sürükle. Şekil vermek için noktayı sürükle. Nokta eklemek için çizgiye dokun.", "Move a brush drawing" to "Fırça çizimini taşı",
        "No blend" to "Geçiş yok",
        "Top to bottom" to "Yukarıdan aşağı",
        "Side to side" to "Yandan yana",
        "Middle out" to "Ortadan dışa",
        "Cheeks" to "Yanaklar",
        "Shadow" to "Gölge",
        "Shine" to "Parlaklık",
        "Painting inside the shape" to "Şeklin içini boyuyorsun",
        "Editable shape" to "Düzenlenebilir şekil",
        "Edit shape" to "Şekli düzenle",
        "Shape %d" to "Şekil %d",
        "There are too many layers. Merge or delete some first." to "Çok fazla katman var. Önce bazılarını birleştir ya da sil.",
        "Soft face" to "Yumuşak yüz",
        "V face" to "V yüz",
        "Round face" to "Yuvarlak yüz",
        "Eye" to "Göz",
        "Closed eye" to "Kapalı göz",
        "Brow" to "Kaş",
        "Nose" to "Burun",
        "Lips" to "Dudak",
        "Smile" to "Gülüş",
        "Long hair" to "Uzun saç",
        "Bob" to "Küt saç",
        "Bangs" to "Kâkül",
        "Bun" to "Topuz",
        "Hair strand" to "Saç teli",
        "Neck" to "Boyun",
        "Top" to "Üst giysi",
        "This is an editable shape. Flatten it to erase it." to "Bu düzenlenebilir bir şekil. Silmek için boyaya çevir.",
        "Draw a loop and it fills with your color. Drag its dots to change the shape, or tap it later to change it again." to "Bir halka çiz, seçtiğin renkle dolsun. Şeklini değiştirmek için noktaları sürükle ya da sonra tekrar dokun.",
        "In the Shapes panel: faces, eyes, lips and hair you can reshape." to "Şekiller panelinde: yeniden şekillendirebileceğin yüzler, gözler, dudaklar ve saçlar.",
        "\"This screen\" is an endless-feeling canvas. Paper sizes are print quality, with a visible edge." to "\"Bu ekran\" sonsuz hissi veren bir tuvaldir. Kâğıt boyutları baskı kalitesindedir ve kenarı görünür.",
    )
}
