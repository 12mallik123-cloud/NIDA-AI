# NIDA AI — الإصدار 0.5.0

مساعد صوتي محلي لهواتف Android. يبدأ المستخدم الخدمة من واجهة NIDA، ثم يستمع التطبيق لعبارة تنبيه مرنة ويحلّل الأوامر الإنجليزية وينفذ الإجراءات المدعومة. تتضمن النسخة واجهة زجاجية جديدة وكرة عائمة متحركة.

## ما الذي تغير في 0.5.0؟

### 1) إصلاح عبارة التنبيه وفصلها عن الأمر

كانت المشكلة أن Vosk قد يكتب اسم NIDA بصيغ قريبة مثل `Nido` أو `Nina` أو `need a`. إذا لم تتطابق العبارة حرفياً مع القائمة القديمة، كان محلل الأوامر يستقبل الجملة كلها، وقد يعاملها كأنها اسم تطبيق.

أضيفت طبقة `NidaSpeechText` مستقلة لتوحيد النص، والتعرف المرن على صيغ التنبيه، وفصل الأمر عن عبارة التنبيه. من أمثلة الصيغ المدعومة:

- `Hey NIDA, open YouTube`
- `Hi Nido, open YouTube`
- `Hey Nido, open YouTube`
- `Hey need a, open WhatsApp`
- `Okay Nina, launch Chrome`
- `Nido, open YouTube`

عند قول عبارة التنبيه وحدها، يفتح NIDA نافذة قصيرة لاستقبال الأمر التالي.

### 2) محلل الأوامر وأسماء التطبيقات

- لم يعد NIDA يعامل جملة عادية كاملة كأنها اسم تطبيق. يتطلب فتح التطبيق فعل أمر مثل open أو launch أو start أو switch to.
- تطبيع أسماء شائعة يغيّرها التعرف الصوتي: `you tube` → `youtube`، و`what's app` → `whatsapp`، و`face book` → `facebook`.
- مطابقة مرنة لأسماء التطبيقات المثبتة مع قبول اختلاف حرف بسيط في الاسم.
- دعم صيغ مثل `could you open YouTube` و`please launch WhatsApp`.
- إضافة أمثلة لأوامر أكثر شيوعاً في الواجهة.

### 3) تشخيص ما سمعه النظام

تحتفظ شاشة NIDA بآخر نص تم التعرف عليه، والأمر الذي استُخرج منه، والنتيجة التي أعادها محرك التنفيذ. إذا لم يلتقط عبارة التنبيه، سيعرض آخر كلام مسموع ويفيد بأنه ينتظر التنبيه بدلاً من تجاهل الصوت بصمت.

### 4) إعادة تصميم الواجهة

- خلفية داكنة متدرجة.
- بطاقات زجاجية ذات تدرجات ولمعان خفيف وحدود شفافة.
- كرة أكبر مع حلقات ضوئية وحركة دوران وتنفس.
- مؤشرات حالة صغيرة للميكروفون والإشعارات والفقاعة.
- أمثلة للأوامر وسجل آخر نتيجة.
- قسم إعدادات واضح.

## كيفية الاختبار

بعد تثبيت APK:

1. افتح NIDA واسمح بالميكروفون. خيار `Allow only while using the app` هو المطلوب.
2. اسمح بالإشعارات والظهور فوق التطبيقات الأخرى.
3. اضغط **Enable floating assistant** من داخل NIDA.
4. انتظر حتى يظهر `Offline English model ready`.
5. اخرج إلى YouTube أو الشاشة الرئيسية.
6. قل بوضوح وبسرعة طبيعية: `Hi Nido, open YouTube`.
7. اختبر أيضاً: `Hey NIDA, open WhatsApp`.

لا يلزم الضغط على الكرة بعد تفعيل المساعد. الكرة العائمة تعرض أن الخدمة نشطة؛ وعبارة التنبيه هي التي تفتح تنفيذ الأمر.

## أوامر أساسية

- `Hey NIDA, open YouTube`
- `Hi Nido, open WhatsApp`
- `Hey NIDA, open Chrome`
- `Hey NIDA, volume up`
- `Hey NIDA, volume down`
- `Hey NIDA, set volume to 40 percent`
- `Hey NIDA, go back`
- `Hey NIDA, go home`
- `Hey NIDA, show recent apps`
- `Hey NIDA, scroll down`
- `Hey NIDA, open Wi-Fi settings`
- `Hey NIDA, search for weather in Hargeisa`

أوامر التنقل مثل Back وHome والتمرير تحتاج إلى تمكين Accessibility يدوياً. فتح التطبيقات وضبط الصوت لا يعتمد على هذه الصلاحية.

## كيف يعمل التعرف الصوتي؟

- يستخدم NIDA نموذج Vosk الصغير باللغة الإنجليزية محلياً.
- يلتقط الصوت من Android `AudioRecord` ويغذيه إلى محرك Vosk.
- `NidaSpeechText` تنظف نتائج ASR وتفصل عبارة التنبيه عن بقية الأمر.
- `NidaCommandEngine` يحول الأمر إلى فعل محدد ثم ينفذه.
- لا تُرسل عينات الصوت إلى خدمة تعرف سحابية ضمن هذا المسار المحلي.

هذا الإصدار يحسّن التعامل مع اختلافات معروفة في كتابة عبارة التنبيه وأسماء التطبيقات؛ لكنه لا يحوّل Vosk إلى نموذج محادثة عام. جودة التعرف لا تزال تتأثر بالضوضاء واللهجة وسرعة الكلام، وقد تتطلب إضافة نموذج ASR أقوى أو محرك Keyword Spotting مستقل في جولة لاحقة.

## البطارية والخلفية

يجب تشغيل خدمة الميكروفون من واجهة NIDA وهي ظاهرة للمستخدم. بعد ذلك تبقى خدمة foreground مع إشعار دائم. الاستماع المستمر وقفل CPU يستهلكان بطارية؛ أوقف NIDA عند عدم الحاجة. قد تحتاج إلى ضبط بطارية التطبيق في Samsung على Unrestricted إذا أوقف One UI الخدمة.

## بناء واختبار APK عبر GitHub Actions

كل Push إلى `main` يشغّل:

1. تنزيل نموذج Vosk الإنجليزي.
2. تشغيل اختبارات `NidaSpeechTextTest` (wake phrase + normalization).
3. بناء APK.
4. رفع `NIDA-AI-debug-APK` كـArtifact.

افتح Actions في المستودع، اختر أحدث تشغيل ناجح، ثم نزّل الـArtifact وفك ملف ZIP لتجد APK.

المتطلبات: JDK 17، Gradle 8.13، Android SDK 36.

## مصادر المشروع

- Vosk Android: https://github.com/alphacep/vosk-api
- sherpa-onnx (مرجع لخيار Keyword Spotting مستقل مستقبلاً): https://github.com/k2-fsa/sherpa-onnx
- Android microphone foreground service: https://developer.android.com/develop/background-work/services/fgs/service-types
