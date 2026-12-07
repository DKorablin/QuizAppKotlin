# Приложение не использует рефлексию над собственными классами: JSON читается как дерево (JsonElement),
# а ViewBinding и Navigation Component сохраняют нужные правила через consumer-rules библиотек.

# Сохраняем номера строк для читаемых стек-трейсов.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
