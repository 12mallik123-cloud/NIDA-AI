# NIDA AI — الإصدار 0.6.0

مساعد صوتي محلي لنظام Android. ابدأ الخدمة من واجهة NIDA، ثم قل عبارة التنبيه واتبعها بطلبك باللغة الإنجليزية. يجمع الإصدار بين اكتشاف مستقل لعبارة التنبيه، والتعرف على الكلام، ومحلل أوامر محلي، وواجهة زجاجية تفاعلية.

## ما الجديد في 0.6.0؟

### الصوت والتنبيه
- sherpa-onnx Keyword Spotting يكتشف عبارة التنبيه محلياً، باستخدام نموذج English Zipformer KWS صغير.
- صيغ التنبيه التي يجري إعدادها: `Hey NIDA` و`Hi NIDA` و`Hey Nido` و`Hi Nido` و`Hey Need a` و`Okay Nina`.
- Vosk يستمر في تحويل الجملة بعد التنبيه إلى نص وفهم الأمر. المحركان منفصلان: sherpa-onnx للتنبيه، وVosk لتفريغ الكلام.
- في حال تعذر تحميل نموذج التنبيه، يعود التطبيق إلى التقاط عبارة التنبيه بواسطة Vosk.
- مستوى صوت الميكروفون يغذي الكرة العائمة والكرة الرئيسية في الواجهة.

### فهم الأوامر والوكيل المحلي
- يدعم عدة أفعال ضمن الطلب نفسه، عند وضوح الفعل التالي: `open YouTube and then set volume to forty percent`.
- يفهم أرقاماً منطوقة في أوامر الصوت والمؤقت، مثل `set volume to forty percent` و`set a timer for ten minutes`.
- يتذكر آخر تطبيق لتلبية متابعات مثل `open it again` و`open last app`.
- يدعم تعبيرات طبيعية لفتح التطبيقات مثل `take me to YouTube` و`bring up WhatsApp`.
- أوامر إضافية: لقطة شاشة، قفل الشاشة، وقائمة الطاقة. هذه الأوامر تتطلب تفعيل Accessibility.
- يستمر دعم فتح التطبيقات، الصوت، التنقل، الإعدادات، التنبيهات، المؤقتات، البحث، والبطارية.

### الهوية والواجهة
- شعار NIDA vector أصلي، يُنشأ عبر Python في `tools/generate_logo.py`، مع أيقونات Android adaptive.
- شاشة رئيسية أقل ازدحاماً تركز على الكرة، الحالة، وزر واحد واضح.
- كرة شفافة زجاجية بحلقات قوس قزح ولمعان متفاعل مع الصوت.
- مؤشرات مختصرة للميكروفون والإشعارات والفقاعة، مع عرض آخر نتيجة تشخيصية.

## طبيعة الذكاء الاصطناعي وحدوده

هذا الإصدار **وكيل أوامر صوتي محلي**، وليس نموذج محادثة عام مثل ChatGPT. يمكنه تحويل الكلام إلى سلسلة نوايا مدعومة ثم تنفيذها على الهاتف. لا يستخدم API مدفوعاً أو خادماً خارجياً في مسار الصوت هذا. لا أصفه بأنه يفهم أي جملة أو ينفذ أي شيء؛ الأوامر غير الموجودة في قائمة القدرات ستُعرض كطلب غير معروف.

## التثبيت والإعداد

1. ثبّت APK وافتح NIDA.
2. امنح إذن الميكروفون. خيار `Allow only while using the app` هو المناسب؛ لا حاجة إلى إذن ميكروفون دائم.
3. اسمح بالإشعارات والظهور فوق التطبيقات الأخرى.
4. فعّل Accessibility من إعدادات Android عند الحاجة إلى Back وHome والتمرير ولقطات الشاشة وقفل الشاشة.
5. اضغط `Start NIDA` من التطبيق وهو ظاهر، وانتظر اكتمال تحميل النماذج.
6. انتقل إلى تطبيق آخر وقل: `Hey NIDA, open YouTube`.

تظهر خدمة الميكروفون بإشعار Android دائم ما دامت تعمل. لا تضغط الكرة بعد التفعيل؛ يمكنك لمس الكرة لفتح نافذة استماع يدوية قصيرة.

## أمثلة للأوامر

- `Hey NIDA, open YouTube`
- `Hey NIDA, take me to WhatsApp`
- `Hey NIDA, open it again`
- `Hey NIDA, open YouTube and then set volume to forty percent`
- `Hey NIDA, volume up`
- `Hey NIDA, set a timer for ten minutes`
- `Hey NIDA, take a screenshot`
- `Hey NIDA, lock my phone`
- `Hey NIDA, go back`
- `Hey NIDA, go home`
- `Hey NIDA, scroll down`
- `Hey NIDA, search for weather in Hargeisa`

قد يختلف التعرف باختلاف اللهجة والضوضاء والميكروفون. النموذج الصوتي هنا إنجليزي؛ لا يَعِد هذا الإصدار بفهم العربية المنطوقة.

## الخصوصية والبطارية

يُعالج الصوت على الهاتف محلياً، ولا تُرسل عينات الميكروفون إلى خدمة سحابية في هذا المسار. الاستماع المستمر وقفل CPU يستهلكان بطارية. أوقف NIDA عند عدم الحاجة إليه. على أجهزة Samsung، قد يلزم ضبط استخدام البطارية إلى Unrestricted حتى لا يوقف One UI الخدمة في الخلفية.

## بناء APK محلياً

المتطلبات: JDK 17، Gradle 8.13، Android SDK 36، اتصال إنترنت لتنزيل الاعتماديات والنماذج.

```bash
python3 tools/generate_logo.py
gradle --no-daemon :app:testDebugUnitTest
gradle --no-daemon :app:assembleDebug
```

## GitHub Actions

كل Push إلى `main` يشغّل تلقائياً:
1. توليد شعار NIDA vector.
2. تنزيل نموذج Vosk الإنجليزي.
3. تنزيل نموذج sherpa-onnx KWS وإنشاء ملف الكلمات المخصص لعبارة التنبيه.
4. تشغيل اختبارات تطبيع الكلام ومحلل الأوامر.
5. بناء APK ورفعه كـArtifact باسم `NIDA-AI-v0.6.0-final`.

## المصادر والإسناد

- Vosk Android: https://github.com/alphacep/vosk-api
- sherpa-onnx: https://github.com/k2-fsa/sherpa-onnx
- نموذج English KWS: https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models
- أكد مطور sherpa-onnx أن ترخيص Apache 2.0 يغطي مجلد نموذج KWS في نقاش المشروع: https://github.com/k2-fsa/sherpa-onnx/issues/3802
- Android microphone foreground services: https://developer.android.com/develop/background-work/services/fgs/service-types

## ما الذي لم يتم التحقق منه؟

نجاح اختبارات JVM وبناء APK يثبتان سلامة التجميع والوظائف البرمجية التي تغطيها الاختبارات، ولا يثبتان دقة الميكروفون في كل لهجة أو استمرار الخدمة على كل إعدادات Samsung. يلزم اختبار الاستخدام الفعلي على Galaxy A15 قبل اعتبار السلوك الصوتي معتمداً نهائياً.
