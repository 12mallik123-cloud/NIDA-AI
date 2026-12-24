# NIDA AI — الإصدار 0.2.1 (Voice reliability fix)

## ما الذي تم إصلاحه؟

- يستخدم NIDA الآن مزود التعرف الصوتي الافتراضي الذي يختاره Android بدلاً من فرض محرك on-device قد لا يحتوي على نموذج en-US.
- لم يعد التطبيق يخفي أخطاء SpeechRecognizer؛ ستظهر أسباب مثل عدم وجود كلام، انقطاع الشبكة، رفض الميكروفون أو انشغال خدمة التعرف في إشعار NIDA.
- يحفظ التطبيق آخر نص تم التعرف عليه ونتيجة الأمر في قسم Voice Diagnostics.
- إذا سمع NIDA كلاماً دون عبارة التنبيه، سيعرض ما سمعه ويطلب عبارة “Hey NIDA” بدلاً من تجاهل الصوت بصمت.
- أضيفت إرشادات داخل التطبيق لفتح App info ثم Allow restricted settings.
- أضيفت طريقة مباشرة لفتح صفحة معلومات NIDA.

## إصلاح Accessibility على Android

عند تثبيت APK من خارج متجر Google Play، قد يمنع Android تفعيل Accessibility حتى تسمح بالتقييدات يدوياً:

1. افتح NIDA AI.
2. اضغط **Open NIDA app info**.
3. في صفحة App info، اضغط القائمة ⋮ أعلى الشاشة.
4. اختر **Allow restricted settings** وأكد العملية.
5. ارجع إلى Settings → Accessibility → Installed apps → NIDA AI.
6. فعّل NIDA AI بعد مراجعة الصلاحية.

لا يستطيع التطبيق إزالة هذا الحظر برمجياً، فهذا قرار أمني من Android. صلاحية Accessibility حساسة؛ فعّلها فقط لأنك تثق في مصدر التطبيق وكوده. في هذا المشروع لا تطلب الخدمة قراءة محتوى الشاشة (canRetrieveWindowContent=false).

## تشغيل التحكم الصوتي

1. افتح NIDA AI.
2. اسمح بالميكروفون والإشعارات.
3. اضغط **Start background listening** بينما التطبيق ظاهر.
4. انتقل إلى أي تطبيق آخر.
5. قل “Hey NIDA, open YouTube” أو “Hey NIDA, volume up”.
6. افتح NIDA → Voice Diagnostics إذا لم ينفذ الأمر، واقرأ آخر نتيجة.
7. أوقف المساعد من إشعار NIDA أو من داخل التطبيق.

على Android 14 وما بعده يجب بدء خدمة الميكروفون أثناء ظهور التطبيق للمستخدم. تبقى الخدمة نشطة بإشعار واضح. لا توجد طريقة مشروعة لتجاوز قيد النظام أو تشغيل ميكروفون مخفي.

## أوامر مدعومة

- Open WhatsApp / YouTube / Chrome / Maps / Instagram / Facebook / Telegram / TikTok
- Volume up / Volume down / Mute / Unmute
- Set volume to 40 percent
- Go back / Go home / Show recent apps / Show notifications
- Scroll down / Scroll up
- Lock phone / Take screenshot
- Open Wi-Fi settings / Open Bluetooth settings / Open Settings
- Search for [query]
- Stop listening

يمكن ربط حتى ثلاثة أوامر بكلمة then أو and then. محرك الأوامر في هذا الإصدار deterministic/offline-first ولا يمثل نموذج محادثة عاماً.

## ملاحظة عن SpeechRecognizer

واجهة Android SpeechRecognizer ليست مصممة للتعرف المستمر المفتوح طوال الوقت؛ إعادة فتح جلسات التعرف قد تستهلك البطارية والبيانات، ويعتمد السلوك على مزود Android الموجود على الهاتف. الإصدار الحالي يستخدم جلسات قصيرة متتابعة لتقليل فترات الصمت، ويعرض أخطاء المزود لتسهيل التشخيص. يمكن إضافة محرك wake-word/ASR محلي مخصص في إصدار لاحق بعد اختبار الأداء على Samsung A15.

## Build

GitHub Actions builds a debug APK on every push to main. Open the latest successful run under Actions, download the NIDA-AI-debug-APK artifact ZIP, extract it, and install the APK.
