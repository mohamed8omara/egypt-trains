# قطارات مصر — Egypt Trains

[![License: MIT](https://img.shields.io/badge/license-MIT-green.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-Android%207.0%2B-brightgreen.svg)](https://github.com/mohamed8omara/egypt-trains/releases/latest)
[![Latest release](https://img.shields.io/github/v/release/mohamed8omara/egypt-trains?label=latest)](https://github.com/mohamed8omara/egypt-trains/releases/latest)

تطبيق أندرويد عربي للاستعلام عن مواعيد وأسعار قطارات السكك الحديدية المصرية: بلا إعلانات، بلا حساب، والحساب كله على جهازك.

**[آخر نسخة للتحميل](https://github.com/mohamed8omara/egypt-trains/releases/latest)** · [سجل التغييرات](CHANGELOG.md) · [المصادر والنسبة](app/SOURCES_AND_ATTRIBUTION.md)

## الفهرس

- [عن التطبيق](#عن-التطبيق)
- [التحميل والتثبيت](#التحميل-والتثبيت)
- [الميزات](#الميزات)
- [الإصدارات](#الإصدارات)
- [البيانات والمصادر](#البيانات-والمصادر)
- [البناء من المصدر](#البناء-من-المصدر)
- [بنية المشروع](#بنية-المشروع)
- [ملاحظات](#ملاحظات)
- [الترخيص](#الترخيص)
- [English](#english)

## عن التطبيق

قطارات مصر تطبيق أندرويد مكتوب بـ Java مباشرة، بدون AndroidX ولا مكتبات تشغيل خارجية. بيشتغل أوفلاين على قاعدة محلية مضمنة في التطبيق (904 محطة، 798 رحلة في الجدول اليومي، 17,556 زوج محطات)، ولما يكون فيه إنترنت بيجيب الرحلات من واجهة حجز الهيئة القومية لسكك حديد مصر.

- اسم الحزمة: `com.instinct.egytrains`
- أندرويد 7.0 وأحدث (minSdk 24)، targetSdk 34
- واجهة عربية بالكامل، أرقام عربية

## التحميل والتثبيت

1. افتح [صفحة الإصدارات](https://github.com/mohamed8omara/egypt-trains/releases/latest) ونزّل ملف `egypt-trains-2.4-24.apk`.
2. افتح الملف من التنزيلات. لو أندرويد طلب السماح بالتثبيت من مصدر غير معروف، اسمح للتطبيق اللي بتفتح منه الملف.
3. لو عندك نسخة قديمة متثبتة، التحديث بيتثبت فوقها لأن كل النسخ موقعة بنفس المفتاح.

كل نسخة ليها صفحة إصدار مستقلة فيها الـAPK بتاعها وملاحظاتها: [Releases](https://github.com/mohamed8omara/egypt-trains/releases).

## الميزات

**البحث والرحلات**
- بحث من محطة لمحطة على كل المحطات الـ904، مع تبادل من/إلى وتاريخ السفر.
- بحث في تبويب القطارات برقم القطار أو باسم أي محطة يمر بها.
- البحث العربي بيتجاهل الهمزات والياء والألف المقصورة والتاء المربوطة والتشكيل والتطويل والمسافات: «بورسعيد» و«بور سعيد» يجدوا نفس المحطة.

**تفاصيل القطار**
- كل توقف في المسار باسمه مع الوصول والقيام وزمن الوقوف بالدقائق.
- المسافة من التوقف السابق، والمسافة التراكمية تحت اسم المحطة، والإجمالي في الهيدر.
- علامة «اليوم التالي» للتوقفات اللي بعد منتصف الليل.
- أنواع الدرجات وأسعارها لما واجهة الهيئة ترجّعها، و«غير متاح» لما ما ترجّعهاش.

**الواجهة**
- أربعة تبويبات: المنزل، المحطات، القطارات، القائمة.
- مظهر تلقائي/فاتح/غامق يتبع الهاتف افتراضيًا، وحجم خط بثلاث درجات.
- خط خبرات مضمّن في التطبيق.

**البيانات**
- قاعدة محلية مضمنة تشتغل بدون إنترنت من أول تشغيل.
- زر «تحديث قاعدة البيانات» في الشاشة الرئيسية بيعرض آخر تحديث ونتيجته.
- تحديث تلقائي واحد صامت بعد التثبيت أو الترقية، وبعد كده التحديث بإيدك.

## الإصدارات

كل نسخة في تاريخ المشروع كوميت ووسم مستقل (`v0.1` لحد `v2.4`)، وكل وسم ليه Release فيه الـAPK. التغييرات كاملة في [CHANGELOG.md](CHANGELOG.md).

## البيانات والمصادر

- المواعيد والقطارات والمحطات من الجدول الرسمي والبحث الحي للهيئة القومية لسكك حديد مصر (ENR). البحث الحي بيستخدم واجهة غير موثقة في `obs.enr.gov.eg` وممكن تتغير أو تتوقف، والتطبيق بيرجع للبيانات المحفوظة لو حصل كده.
- البيانات المضمنة لقطة محفوظة، مش ضمان لتوافر المقاعد أو لاستمرار المواعيد والأسعار. راجع المواعيد قبل السفر.
- تفاصيل المصادر الخارجية وحدود استخدامها في [app/SOURCES_AND_ATTRIBUTION.md](app/SOURCES_AND_ATTRIBUTION.md).
- التطبيق مستقل وغير تابع للهيئة القومية لسكك حديد مصر.

## البناء من المصدر

محتاج JDK 17+ وAndroid SDK Platform 34 وBuild Tools 34.0.0.

```bash
export ANDROID_HOME=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk-17
cd app
bash build.sh
```

بيطلع APK غير موقّع في `app/dist/`. للتوقيع:

```bash
export KEYSTORE=/path/to/release-key.jks
export KS_PASS='...'          # كلمة سر المخزن
export KEY_PASS='...'         # كلمة سر المفتاح (افتراضيًا نفس كلمة المخزن)
export KEY_ALIAS=android      # اختياري
bash build.sh
```

التحديث فوق نسخة متثبتة لازم يكون بنفس مفتاح التوقيع الأصلي وإلا أندرويد بيرفض التثبيت.

ملفات Gradle موجودة لفتح المشروع في Android Studio، لكن مسار البناء المشحون هو `build.sh`، ورقم الإصدار بيتقرأ من `AndroidManifest.xml` (ملفات Gradle اتكتبت في 1.2 ورقم الإصدار اللي جواها لسه 1.2).

## بنية المشروع

```
app/
  AndroidManifest.xml
  build.sh               بناء APK مباشرة بأدوات SDK
  src/com/instinct/egytrains/   كود Java
  res/                   الموارد والأيقونة
  assets/                قاعدة المحطات والأزواج والجدول، وخط خبرات
  tools/validate_data.py فحص سلامة البيانات
  build.gradle, settings.gradle, gradle.properties
```

## ملاحظات

- المستودع ما فيهوش أي keystore أو كلمة سر أو مفتاح توقيع. لو بنيت نسخة للنشر، استخدم مفتاحك الخاص.
- مشروع Firebase المستخدم في نسخ التطوير إعداداته مفتوحة للقراءة والكتابة، وهي مش مناسبة لإطلاق عام، ولازم تتقفل قبل أي نشر واسع.
- المفتاح الموجود في `Net.java` هو مفتاح Firebase العام (بيتضمن جوه الـAPK نفسه)، مش سر.

## الترخيص

الكود تحت رخصة MIT، شوف [LICENSE](LICENSE) — حقوق النشر 2026 Mohamed Omara.

الرخصة على الكود بس، وما بتشملش:
- بيانات المواعيد والمحطات والأسعار، وهي ملك الهيئة القومية لسكك حديد مصر.
- خط خبرات في `app/assets/fonts/`، وهو خط طرف ثالث وحقوقه لصاحبه.

## English

Egypt Trains is an Arabic-first Android app for Egyptian National Railways timetables and fares. Java, no AndroidX, no runtime libraries, no ads, no account. It ships a bundled local database (904 stations, 798 daily trains, 17,556 station pairs) so it works offline, and pulls live results from ENR's booking endpoint when online.

- Package `com.instinct.egytrains`, minSdk 24, targetSdk 34.
- Download the latest APK from [Releases](https://github.com/mohamed8omara/egypt-trains/releases/latest).
- Build with JDK 17 and Android SDK 34: `cd app && bash build.sh`.
- Every version is a commit and a tag (`v0.1` … `v2.4`) with its own release; see [CHANGELOG.md](CHANGELOG.md).
- Licence: MIT for the code. ENR timetable data and the bundled Khebrat font are third-party and not covered by it.
