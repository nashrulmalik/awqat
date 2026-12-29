<p align="center"><img src="play/graphics/icon-512.png" width="112" alt="أيقونة Awqat"></p>

<h1 align="center" dir="rtl">Awqat (أوقات)</h1>

<p align="center" dir="rtl">
تطبيق لأوقات الصلاة على أندرويد 10 والأحدث، بأسلوب Material 3 Expressive.<br>
بلا إعلانات ولا حسابات ولا خوادم.
</p>

<p align="center"><a href="README.md">English</a> · <a href="README.id.md">Bahasa Indonesia</a> · <a href="https://nashrulmalik.github.io/awqat/privacy/">سياسة الخصوصية (بالإنجليزية)</a></p>

<p align="center" dir="rtl">
<img src="play/graphics/readme-ar/2-today.png" width="24%" alt="شاشة اليوم: أوقات الصلاة والعد التنازلي">
<img src="play/graphics/readme-ar/1-year.png" width="24%" alt="شاشة السنة: رسم بياني لتغير وقت الظهر مع وقت مثبت">
<img src="play/graphics/readme-ar/4-qibla.png" width="24%" alt="شاشة القبلة: بوصلة نحو الكعبة">
<img src="play/graphics/readme-ar/5-settings.png" width="24%" alt="شاشة الإعدادات: الإشعارات والكتم التلقائي والموقع وطريقة الحساب">
</p>

<p align="center"><img src="play/graphics/readme-ar/widget.png" width="60%" alt="أداة 4×1 تعرض الصلوات الخمس وشريط العد التنازلي"></p>

<div dir="rtl">

> **الحالة:** يجري التحضير للاختبار المغلق على Google Play. قارن الأوقات بالتقويم الرسمي أو بمسجدك المحلي.

## الميزات

- **اليوم**: أوقات الصلوات الخمس وعد تنازلي والتاريخ الهجري. في وقت الفجر يكون العد حتى الشروق. وفي جنوب شرق آسيا يظهر وقت الإمساك أيضًا خلال رمضان.
- **السنة**: رسم بياني يوضح تغير أوقات الصلاة على مدار السنة. ثبّت ساعة واحدة، مثل الظهر عند 12:00، لترى هل تقع ضمن وقت الصلاة كل يوم.
  وحيث تتغير الساعة، يكون للتوقيت الصيفي والتوقيت العادي وقت مثبت لكل منهما.
- **الإشعارات** عند دخول وقت الصلاة، للصلوات التي تختارها.
- **المنبهات** المرتبطة بالصلاة أو الشروق أو الضحى أو الإمساك أو منتصف الليل أو الثلث الأخير منه، مثل 30 دقيقة قبل الفجر، مع اختيار الأيام والصوت.
- **القبلة**: بوصلة نحو الكعبة من الموقع المختار، مصححة إلى الشمال الحقيقي.
- **أداة 4×1**: الموقع والتاريخ والصلوات الخمس وشريط يتناقص حتى الصلاة التالية. ويمكن إضافة الشروق والضحى من الإعدادات.
- **أداة العد التنازلي**: الصلاة التالية فقط مع الموقع والتاريخ، بجانب حلقة تتناقص حتى يحين وقتها.
- **الكتم التلقائي** عند دخول وقت الصلاة أو عند الساعة المثبتة، ثم إعادة الصوت بعد ذلك.
- **21 لغة**، مع دعم الكتابة من اليمين إلى اليسار.

## البناء

تحتاج إلى JDK 21 وAndroid SDK 37.

</div>

<div dir="ltr">

```bash
./gradlew :app:assembleDebug
```

</div>

<div dir="rtl">

الاختبارات، وهي تحفظ أيضًا لقطات الشاشة في `app/build/screenshots`:

</div>

<div dir="ltr">

```bash
./gradlew :app:testDebugUnitTest
```

</div>

<div dir="rtl">

## البنية

| المجلد | المحتوى |
|---|---|
| `core` | حساب الأوقات وتحليل الوقت المثبت وجدول الكتم (Kotlin فقط) |
| `data` | الإعدادات وقائمة المدن وموقع الجهاز |
| `silence` | الكتم التلقائي |
| `alarm` | المنبهات المرتبطة بأوقات الصلاة |
| `notice` | إشعار دخول وقت الصلاة |
| `widget` | أداة 4×1 |
| `ui` | شاشات Compose |

## الكتم التلقائي وأندرويد 17

يتجاهل أندرويد 17 استدعاء <code dir="ltr">AudioManager.setRingerMode()</code> من الخلفية دون إظهار خطأ. لذلك:

- **صامت** يستخدم قاعدة «عدم الإزعاج» الخاصة بالتطبيق (`AutomaticZenRule`)، وتبقى المنبهات والوسائط مسموعة.
- **اهتزاز** يغيّر وضع الرنين عبر خدمة أمامية قصيرة، وهذا يتطلب إبقاء `targetSdk` عند 36.

## اللغات

النصوص موجودة في <code dir="ltr">app/src/main/res/values-*</code>. لإضافة لغة، أضفها أيضًا إلى `res/xml/locales_config.xml` وإلى `LANGUAGES` في `SettingsScreen.kt`. لم يراجع الترجمات متحدثون أصليون بعد، ومنها هذه الصفحة.

## تراخيص الجهات الأخرى

الأيقونات من [Material Symbols](https://github.com/google/material-design-icons) (Apache 2.0).
النصوص بخط [Google Sans](https://github.com/googlefonts/googlesans) (SIL Open Font License 1.1).

## النشر على Google Play

ملفات الاختبار المغلق وخطواته في [play/PANDUAN.md](play/PANDUAN.md) (بالإندونيسية).

</div>
