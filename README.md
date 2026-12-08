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
