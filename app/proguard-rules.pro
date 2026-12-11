# 應用自身代碼整包保留。
#
# 本專案沒有反射框架，理論上全混淆也能跑；但輸入法服務、Compose 生成的類
# 一旦被改名，崩潰堆棧幾乎沒法讀，排查成本遠高於省下來的那幾 MB。
# 體積大頭在第三方庫（Material 圖標、Compose 運行時），保留自己這一包
# 不影響那部分被裁剪——實測 dex 仍從 68MB 降到 8MB 以內。
-keep class com.mjyuttype.ime.** { *; }

# 崩潰棧保留行號，混淆後仍能對上源碼行。
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# kotlinx.serialization 的序列化器是編譯期生成、運行時按名字反射查找的，
# 不能被移除或改名，否則反序列化會拋 SerializationException。
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
