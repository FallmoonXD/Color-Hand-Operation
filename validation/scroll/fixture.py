from pathlib import Path
import os,subprocess,zipfile
ROOT=Path(__file__).resolve().parents[2]
PACKAGE="dev.edgeflow.scrollfixture"
def build_fixture():
    build=ROOT/'.checks/scroll-fixture'
    sdk=Path(os.environ.get('ANDROID_SDK_ROOT') or ROOT/'.toolchains/android-sdk')
    bt=sdk/'build-tools/36.0.0';android=sdk/'platforms/android-35/android.jar'
    classes=build/'classes';dex=build/'dex'
    classes.mkdir(parents=True,exist_ok=True);dex.mkdir(exist_ok=True)
    def run(*args): subprocess.run(list(map(str,args)),check=True,capture_output=True)
    run('javac','--release','17','-encoding','UTF-8','-cp',android,'-d',classes,Path(__file__).with_name('ScrollActivity.java'))
    run(bt/'d8.bat','--min-api','33','--lib',android,'--output',dex,*classes.rglob('*.class'))
    manifest=build/'AndroidManifest.xml'
    manifest.write_text(f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{PACKAGE}" android:versionCode="1" android:versionName="1"><uses-sdk android:minSdkVersion="33" android:targetSdkVersion="35"/><application android:label="CHO scroll test" android:allowBackup="false" android:theme="@android:style/Theme.Material.Light.NoActionBar"><activity android:name=".ScrollActivity" android:exported="true"/></application></manifest>',encoding='utf-8')
    raw,aligned,apk=[build/name for name in ['raw.apk','aligned.apk','fixture.apk']]
    run(bt/'aapt2.exe','link','-I',android,'--manifest',manifest,'-o',raw)
    with zipfile.ZipFile(raw,'a') as z:z.write(dex/'classes.dex','classes.dex')
    run(bt/'zipalign.exe','-f','4',raw,aligned)
    run(bt/'apksigner.bat','sign','--ks',Path.home()/'.android/debug.keystore','--ks-pass','pass:android','--out',apk,aligned)
    return apk
