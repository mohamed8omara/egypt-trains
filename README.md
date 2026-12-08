# قطر مصر — Android source (Java)

تطبيق للاستعلام عن مواعيد وأسعار القطارات في مصر، مبني بـ Java مباشرةً دون AndroidX أو مكتبات تشغيل خارجية.

## مواصفات المشروع

- Package: `com.instinct.egytrains`
- minSdk: 24 (Android 7.0)
- targetSdk: 34
- JDK: 17 أو أحدث
- Android SDK Platform 34 + Build Tools 34.0.0
- بيانات محلية مضغوطة: 904 محطة و17,556 مساراً.

## ما تم تحسينه في هذه النسخة

- إعادة تصميم الواجهة بألوان كحلي/فيروزي وخلفية فاتحة ومساحات وبطاقات مستديرة.
- تحديث أيقونة التطبيق لتتناسق مع الهوية البصرية.
- تحسين اختيار محطات القيام والوصول والبحث عن المحطة.
- إظهار تاريخ السفر كاملاً ومنع اختيار تاريخ سابق.
- تحسين بطاقات الرحلات وإبراز أقل سعر ظاهر ومدة الرحلة والمسافة.
- توضيح إمكانية فتح تفاصيل محطات التوقف من بطاقة القطار.
- تحسين رسائل البحث والأخطاء وحالة زر البحث أثناء التنفيذ.
- إضافة إعادة محاولة تجهيز البيانات عند فشل الاستيراد الأول.
- إصلاح إضافة ScrollView لمحتواها مرتين، والتي كانت تمنع إنشاء الشاشة.
- الإبقاء على قاعدة البيانات المحلية والتحديث الخلفي وبيانات المسارات الأصلية.

## بناء APK

يتطلب البناء تثبيت JDK 17+ وAndroid SDK Platform 34 وBuild Tools 34.0.0.

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
bash build.sh
```

ينتج APK غير موقّع باسم `build/egypt-trains-unsigned.apk` عند عدم توفير keystore. للتوقيع:

```bash
export KEYSTORE=/path/to/release-key.jks
export KEY_ALIAS=your_alias
export KEYSTORE_PASSWORD='...'
export KEY_PASSWORD='...'
bash build.sh
```

يجب استخدام مفتاح التوقيع الأصلي للتحديث فوق نسخة مثبتة. لا يتضمن هذا المصدر keystore أو كلمات مروره.

## ملاحظات البيانات والاتصال

- بيانات المحطات والمسارات المضمنة لقطة بيانات وليست ضماناً لتوافر المقاعد أو استمرار المواعيد والأسعار.
- عند توفر الإنترنت، يحاول التطبيق جلب الرحلة من واجهة الحجز الحية؛ يجب مراجعة البيانات النهائية قبل السفر أو الحجز.
- إعداد Firestore الحالي مخصص لنسخة تطوير خاصة. قواعد القراءة والكتابة المفتوحة لا تصلح للنشر العام ويجب تقييدها قبل أي إطلاق عام.
- لم يتم تضمين بيانات اعتماد التوقيع أو اختبار اتصال حي بالخدمات الخارجية ضمن حزمة المصدر.

## الملفات

- `src/`: كود Java
- `res/`: الموارد والأيقونة
- `assets/`: قواعد المحطات والمسارات
- `tools/`: أدوات إدارة/تصدير البيانات
- `build.sh`: بناء APK مباشرة باستخدام أدوات Android SDK

## Build 0.3 changes on top of the redesigned UI

- `assets/timetable.jsonl.gz` added: the official daily timetable (one entry per train with its
  ordered stops, arrival and departure times, and cumulative distance). Imported on first run and
  refreshed once a day by `SyncService` when on Wi-Fi.
- Every stop in a train's route now shows arrival and departure times, taken from that timetable.
- When the booking API has no direct entry for a pair (it refuses some stations entirely, for
  example بلكيم and الجميزة), the app finds every train whose route passes through both stations in
  order and lists it. ENR does not price those pairs, so the card says the price is unavailable.
- `Store` gained the `tt` table; `Net` gained `fetchTimetable`; `Model` gained `segment`/`mins`.

Signing: the release keystore is not in this archive. Updates must be signed with the same key as
0.1 and 0.2 or Android will refuse to install them over the existing app.

## Build 1.1 changes on top of 1.0

- `TrainRepo` is now an index, not a scan: a map from train number to train, a map from station to
  the trains that call there (sorted by the minute they leave that station), and a per-train map
  from station to its position on the route. `departing`, `between`, `depAt` and `arrAt` are
  lookups. The index is built once, off the UI thread, and rebuilt after a refresh.
- New `TrainActivity`: one train, every stop, with arrival, departure and distance for each stop.
  Reached from every train row in the home, stations and trains tabs. The stop list used to show
  raw station ids for every stop except the two ends; it now names every stop.
- The trains tab search matches the train number or any station the train calls at. It used to
  compare the query against station ids, so searching a station name found nothing.
- The four tabs keep their state. Returning from a train detail or from Settings no longer throws
  away the chosen stations, the class filter or the search text.
- All 904 stations are listed and searchable everywhere with no "starter" filter and no 400-row
  cap on the station search. A station with no service shows `0 قطار يومي` and says so.
- Fixed a midnight wrap: a stop with arrival 23:58 and departure 00:05 now shows the departure on
  the next day instead of before the arrival.
- Settings and About show the real version from `MainActivity.VERSION_NAME`.

## Build 1.2

Base: the `egypt-trains-work` tree from the archive the user supplied (which itself started from our
1.0), plus the pieces 1.1 added that the archive did not have.

- Kept from that tree: the Arabic search normalisation in `Store` (NFD, alef/hamza, yaa/alef
  maqsura, taa marbuta, tatweel, diacritics), the removal of the `LIMIT 400` station cap, the
  main/branch marker in the pickers (a label only, nothing is filtered by it), the station top-up
  for older installs, the null-safe progress updates, `tools/validate_data.py`, the Gradle files,
  and the app title "قطارات مصر".
- Ported in from 1.1 because the archive did not have them: `TrainActivity` (every stop with its
  real name, arrival, departure and distance), the station/train indexes, the trains-tab search by
  station name, per-tab state, the midnight departure fix, and the single version string.
- Search now also ignores spacing: "بورسعيد" and "بور سعيد" find the same station, in both the
  station pickers and the trains tab.

`bash build.sh` remains the shipped build path. The Gradle files are for opening the project in
Android Studio; they were not executed here (no Gradle in this environment), so they are
scaffolding, not a verified build.
