# GearNote R8 koruma kuralları (release ve deneme sürümleri)

# ML Kit, açılırken kendi parçalarını (…Registrar sınıfları) adlarıyla arayıp oluşturur (reflection).
# R8 bu sınıfların kurucusunu kodda doğrudan çağrılmadığı için siliyordu; ML Kit başlamıyor, metin tanıma
# NullPointerException veriyordu. Kurucular korunur.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keep class com.google.mlkit.** { <init>(); }
