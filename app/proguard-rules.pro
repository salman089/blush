# Blush Studio release rules.
# Compose, AndroidX and Haze ship their own consumer rules. The two receivers are named in the manifest, so they are kept automatically.
# Keep stack traces readable if something is ever reported.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
