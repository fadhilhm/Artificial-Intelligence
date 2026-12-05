## 1. Cara Pemakaian

### Compile
Jalankan dari direktori root proyek:
```
javac -d bin src/model/*.java src/selection/*.java src/crossover/*.java src/mutation/*.java src/Main.java
```

### Sintaks Eksekusi
```
java -cp bin Main [mode] [parameter] [opsi_seed] [config=<file>]
```

---

## 2. Command yang Tersedia

### Mode Utama (Opsional)
| Command | Fungsi | Contoh |
| :--- | :--- | :--- |
| *(tanpa argumen)* | **Default:** Menjalankan semua 20 test case di `board/` (30 seed) | `java -cp bin Main` |
| `single <file>` | Menjalankan 1 test case tertentu di folder `board/` | `java -cp bin Main single n6_hard_01.txt 1seed` |
| `size <N>` | Menjalankan seluruh kasus (3 normal + 2 hard) untuk ukuran `6`, `10`, `15`, atau `20` | `java -cp bin Main size 10 30seed` |
| `random` | Memilih acak 3 kasus normal + 2 kasus hard lintas ukuran | `java -cp bin Main random 30seed` |
| `all` | Menjalankan seluruh 20 test case di folder `board/` | `java -cp bin Main all 30seed` |

### Opsi Tambahan (Opsional)
* **`<N>seed`**: Menentukan jumlah *random seed* deterministik per kasus (contoh: `1seed`, `10seed`, `20seed`, `30seed`). Default: `30seed`.
* **`config=<file>`**: Menggunakan file konfigurasi custom (contoh: `config=config_pop250.txt`). Default: `config.txt`.

*(Catatan: Pada setiap eksekusi, program secara otomatis menguji seluruh 16 kombinasi model GA / $2^4$ operator).*

### Contoh Perintah Cepat
```bash
# Default: jalankan seluruh 20 papan x 16 model x 30 seed
java -cp bin Main

# 1 seed cepat + tampilkan visualisasi grid solusi di terminal
java -cp bin Main single n6_hard_01.txt 1seed

# Eksperimen 16 kombinasi model x 30 seed pada ukuran 6x6
java -cp bin Main size 6 30seed

# Eksperimen dengan hyperparameter berbeda
java -cp bin Main size 15 20seed config=config_custom.txt
```

---

## 3. Ekspektasi Input & Output (I/O)

### Input
1. **`config.txt`**:
   ```text
   population_size=100
   crossover_rate=0.80
   mutation_rate=0.05
   elitism_rate=0.20
   ```
2. **`board/n{ukuran}_{kesulitan}_{nomor}.txt`** (contoh: `n10_normal_02.txt`):
   * **Baris 1**: Ukuran grid $N$ (`6`, `10`, `15`, atau `20`).
   * **$N$ baris berikutnya**: Karakter papan awal (`.` = kosong, `O` = lingkaran, `-` = garis horizontal, `|` = garis vertikal).
   ```text
   6
   ......
   ...O..
   |....O
   .|....
   ......
   ....-.
   ```

### Output (Folder `output/`)
1. **`output/solusi_<case_id>.txt`**:
   * **Baris 1**: `<jumlah_lollipop> <best_cost>` (5 angka di belakang koma; `0.00000` = solusi valid).
   * **$L$ baris berikutnya**: Koordinat 1-based `<baris> <kolom> <arah_tangkai>` (`UP`, `DOWN`, `LEFT`, `RIGHT`) dengan `(1, 1)` sebagai pojok kiri atas, diikuti visualisasi grid solusi.
   ```text
   14 0.00000
   1 2 RIGHT
   1 5 DOWN
   ...
   ```
2. **`output/hasil_eksperimen.csv`**:
   * Log lengkap setiap *run* berisi kolom: `case_id`, `grid_size`, `difficulty`, `case_num`, `model_id`, `model_code`, `chromosome_type`, `selection`, `crossover`, `mutation`, `pop_size`, `crossover_rate`, `mutation_rate`, `elitism_rate`, `eval_budget`, `seed_index`, `seed_value`, `lollipops_placed`, `best_cost`, `best_fitness`, `solved`, `evaluations_used`, `generations_run`, dan `elapsed_ms`.