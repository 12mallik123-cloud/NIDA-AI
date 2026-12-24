# NIDA AI — الإصدار 0.7.0

مساعد صوتي محلي لنظام Android. شغّل NIDA من التطبيق، ثم قل عبارة التنبيه واتبعها بأمر باللغة الإنجليزية. يجمع الإصدار بين كشف كلمة التنبيه محلياً، والتعرف على الكلام، وتطبيع اللغة، ومحلل نوايا متعدد الخطوات، ومنفّذ أوامر Android، وواجهة زجاجية صوتية الحركة.

## ما الجديد في 0.7.0؟

### فهم الكلام واللغة
- إضافة طبقة Offline Language Understanding توحّد صيغاً مختلفة للطلب قبل تحليل النية؛ مثال: "raise the volume" و"turn up the sound" تصبحان أمراً واحداً.
- فهم صيغ طبيعية أكثر لفتح التطبيقات والتنقل والبحث وإعدادات الهاتف.
- استخراج الأرقام المنطوقة المركبة مثل "one hundred and twenty" بدلاً من الاكتفاء بكلمة رقم واحدة.
- دعم أوامر المؤقت بصيغ رقمية ومنطوقة، بما في ذلك نصف ساعة.
- دعم وقت المنبه المنطوق مثل "set an alarm for seven AM".
- دعم أوامر متتابعة مثل فتح تطبيق ثم إيقاف الموسيقى في نفس الجملة.
- تحسين معالجة أخطاء اسم التنبيه من ASR عندما يكون KWS قد أكد التنبيه بالفعل.
- بوابة VAD تكيفية تمنع إرسال الصمت الطويل إلى Vosk، مع إبقاء KWS يعمل على جميع إطارات الصوت وحفظ ذيل الصمت اللازم لإغلاق الجملة.

### أوامر الهاتف والوسائط
- تشغيل/إيقاف تشغيل الوسائط، التالي، السابق عبر Android media key events.
- فتح التطبيقات من أسماء المشغّل المثبتة على الهاتف.
- التحكم بالصوت، التنقل، الإشعارات، الإعدادات، التمرير، قراءة النص الظاهر عند الطلب، النقر والكتابة عبر Accessibility، المؤقتات والمنبهات، البطارية والبحث.
- أزرار Quick Commands في الواجهة تنفذ الأمر فعلياً عبر الخدمة عندما تكون NIDA نشطة.

### الصوت والهوية
- توسعة صيغ Wake Phrase التي يهيئ لها Vosk وsherpa-onnx مثل Hey/Hi/Hello NIDA، وNido، وNeeda، وNina.
- تحسين الكرة المائية: سطح سائل متحرك داخل الزجاج، تموجات وفقاعات، وحلقة قوس قزح تتفاعل مع مستوى الميكروفون.
- تبسيط الشاشة الرئيسية مع تكبير الكرة، واختصار النصوص، وتحويل الأوامر السريعة إلى عناصر قابلة للنقر.
- شعار vector أصلي مولّد عبر Python وأيقونات Android adaptive.

## بنية الذكاء الاصطناعي وحدوده

هذا إصدار **وكيل أوامر صوتي محلي متخصص**، وليس نموذج محادثة توليدي عام مثل ChatGPT. تتكون المعالجة من:
1. sherpa-onnx لاكتشاف عبارة التنبيه محلياً.
2. Vosk لتحويل الكلام الإنجليزي إلى نص.
3. NidaLanguageUnderstanding لتوحيد المرادفات وصيغ الكلام الشائعة.
4. NidaIntentParser لاستخراج النية والبيانات مثل التطبيق، النسبة، الوقت، ومدة المؤقت.
5. NidaCommandEngine لتنفيذ أوامر Android المدعومة.

لا يتطلب مسار الصوت API مدفوعاً أو خادماً خارجياً. لا يدّعي النظام فهم أي جملة عشوائية؛ إذا لم تطابق الجملة قدرة مدعومة، سيبلغك أنه لم يفهمها. كما أن النموذج الصوتي في هذا الإصدار إنجليزي، وليس تعرّفاً عربياً كاملاً.

## أمثلة للاستخدام

```text
Hey NIDA, open YouTube
Hi NIDA, take me to WhatsApp
Hey NIDA, raise the volume
Hey NIDA, set volume to one hundred and twenty percent
Hey NIDA, set a timer for one hundred and twenty seconds
Hey NIDA, set a timer for half an hour
Hey NIDA, set an alarm for seven AM
Hey NIDA, open YouTube and then pause the music
Hey NIDA, play the next song
Hey NIDA, go back one screen
Hey NIDA, take me home
Hey NIDA, search the web for weather tomorrow
```

ملاحظة: قيمة الصوت تُحصر بين 0 و100 بالمئة. أوامر الوسائط تعتمد على وجود تطبيق أو جلسة وسائط نشطة تستقبل أحداث الوسائط القياسية في Android؛ لا يمكن ضمان استجابة كل تطبيق خارجي لها.

## التثبيت والإعداد

1. ثبّت APK وافتح NIDA.
2. امنح إذن الميكروفون. خيار `Allow only while using the app` هو المناسب؛ لا حاجة إلى إذن ميكروفون دائم.
3. اسمح بالإشعارات والظهور فوق التطبيقات الأخرى.
4. فعّل Accessibility عند الحاجة إلى Back وHome والتمرير ولقطات الشاشة وقراءة/التفاعل مع النص الظاهر.
5. اضغط `Start NIDA` بينما التطبيق ظاهر، وانتظر تحميل النموذجين.
6. انتقل إلى تطبيق آخر وقل: `Hey NIDA, open YouTube`.

تظهر خدمة الميكروفون بإشعار Android دائم ما دامت تعمل. لمس الكرة العائمة يفتح نافذة استماع يدوية قصيرة. ويمكن إيقاف الخدمة من زر التطبيق أو من إشعار NIDA.

## الخصوصية والموارد

- عينات الميكروفون لا تُرسل إلى خادم في مسار التعرف المحلي.
- يوجد محركان محليان يعملان على الصوت: KWS للتنبيه وVosk للتفريغ. هذا يعطي استجابة مستقلة للتنبيه، لكنه يستهلك طاقة أثناء الاستماع المستمر.
- أوقف الاستماع عندما لا تحتاج إليه. على أجهزة Samsung قد يلزم ضبط استخدام بطارية NIDA إلى Unrestricted لمنع إيقاف الخدمة في الخلفية.
- لا يُشغّل هذا الإصدار LLM بحجم 1B أو أكبر؛ لن أضيف نموذجاً ثقيلاً قبل قياس الذاكرة والكمون والحرارة على الجهاز الفعلي.

## بناء APK

المتطلبات: JDK 17، Gradle 8.13، Android SDK 36، اتصال إنترنت لتنزيل الاعتماديات والنماذج.

```bash
python3 tools/generate_logo.py
gradle --no-daemon :app:testDebugUnitTest
gradle --no-daemon :app:assembleDebug
```

GitHub Actions ينفذ توليد الشعار، تنزيل نموذج Vosk ونموذج sherpa-onnx KWS، ترميز كلمات التنبيه، اختبارات الوحدات، ثم تجميع APK ورفعه تحت Artifact باسم `NIDA-AI-v0.7.0-final`.

## المصادر والإسناد

- Vosk Android: https://github.com/alphacep/vosk-api
- sherpa-onnx: https://github.com/k2-fsa/sherpa-onnx
- نماذج sherpa-onnx المتدفقة على Android: https://k2-fsa.github.io/sherpa/onnx/android/apk.html
- KWS model release: https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models
- توضيح مطوّر sherpa-onnx لترخيص نموذج KWS: https://github.com/k2-fsa/sherpa-onnx/issues/3802
- Android media key events: https://developer.android.com/reference/android/media/AudioManager#dispatchMediaKeyEvent(android.view.KeyEvent)
- Android microphone foreground services: https://developer.android.com/develop/background-work/services/fgs/service-types

## التحقق وحدوده

اختبارات JVM تختبر تطبيع اللغة، تحليل النوايا، استخراج الأرقام، تقسيم الأوامر، واسترداد الأمر بعد خطأ اسم التنبيه. نجاحها لا يثبت دقة الميكروفون لكل لهجة أو استمرار الخدمة على كل إعدادات Samsung. ما زال يلزم اختبار فعلي على Galaxy A15 لقياس دقة الكلام، الكمون، الحرارة، واستهلاك البطارية.
