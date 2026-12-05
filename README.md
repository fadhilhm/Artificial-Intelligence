# 1. Compile seluruh file Java
javac model/*.java selection/*.java crossover/*.java mutation/*.java Main.java

# 2. Verifikasi cepat dengan visualisasi papan solusi 6x6
java Main demo

# 3. Jalankan per tahap atau sekaligus (menghasilkan file .csv)
java Main tahap1      # Menghasilkan hasil_tahap1.csv (5.760 run)
java Main tahap2      # Menghasilkan hasil_tahap2a.csv & hasil_tahap2b.csv
java Main pengujian   # Menghasilkan hasil_pengujian_large.csv (60 run)
java Main all         # Menjalankan seluruh tahapan secara berurutan otomatis