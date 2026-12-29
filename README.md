# ماليتي 0.15
## من Termux
1. ثبّت Termux من F-Droid ثم: pkg install git
2. termux-setup-storage، وفك الملف: unzip -o /sdcard/Download/FILE.zip
3. أنشئ مستودعاً فارغاً على GitHub، ثم: git init -b main && git add . && git commit -m first
4. git remote add origin URL && git push -u origin main
5. Actions > آخر تشغيل > Artifacts > نزّل، فك الضغط، وثبّت الـ APK.
## توقيع Release (مرة واحدة)
pkg install openjdk-17
keytool -genkeypair -keystore ~/release.jks -alias maliya -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 ~/release.jks
أضف بـ Settings > Secrets > Actions: KEYSTORE_BASE64 (الناتج) و KEYSTORE_PASSWORD.
احتفظ بنسخة من release.jks وكلمة المرور ولا ترفعها للمستودع.
## التحديث
فك النسخة الجديدة فوق المجلد ثم: git add . && git commit -m update && git push
