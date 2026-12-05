## 1. Cara Pemakaian

### Compile

Jalankan dari direktori root proyek:

```
javac -d bin src/model/*.java src/selection/*.java src/crossover/*.java src/mutation/*.java src/Main.java

```

### Sintaks Eksekusi

```
java -cp bin Main [mode] [parameter] [opsi_seed] [config=<file>] [model=<file>]

```

## 2. Command yang Tersedia

### Mode Utama (Opsional)

| Command | Fungsi | Contoh | 
| ----- | ----- | ----- | 
| *(tanpa argumen)* | **Default:** Menjalankan semua 20 test case di `board/` (30 seed) | `java -cp bin Main` | 
| `single <file>` | Menjalankan 1 test case tertentu di folder `board/` | `java -cp bin Main single n6_hard_01.txt 1seed` | 
| `size <N>` | Menjalankan seluruh kasus (3 normal + 2 hard) untuk ukuran `6`, `10`, `15`, atau `20` | `java -cp bin Main size 10 30seed` | 
| `random` | Memilih acak 3 kasus normal + 2 kasus hard lintas ukuran | `java -cp bin Main random 30seed` | 
| `all` | Menjalankan seluruh 20 test case di folder `board/` | `java -cp bin Main all 30seed` | 

### Opsi Tambahan (Opsional)

* **`<N>seed`**: Menentukan jumlah *random seed* deterministik per kasus (contoh: `1seed`, `10seed`, `20seed`, `30seed`). Default: `30seed`.

* **`config=<file>`**: Menggunakan file konfigurasi hyperparameter custom (contoh: `config=config_pop250.txt`). Default: `config.txt`.

* **`model=<file>`**: Menggunakan file daftar kombinasi model GA custom (contoh: `model=model_top3.txt`). Default: `model.txt`.

*(Catatan: Secara default, `model.txt` berisi `all` sehingga program menguji seluruh 16 kombinasi model GA / $2^4$ operator. Jika `model.txt` belum tersedia, program akan membuatnya secara otomatis saat pertama kali dijalankan).*

### Contoh Perintah Cepat

```
# Default: jalankan seluruh 20 papan x model di model.txt x 30 seed
java -cp bin Main

# 1 seed cepat + tampilkan visualisasi grid solusi di terminal
java -cp bin Main single n6_hard_01.txt 1seed

# Eksperimen 30 seed pada ukuran 6x6
java -cp bin Main size 6 30seed

# Eksperimen dengan hyperparameter dan subset model tertentu
java -cp bin Main size 15 20seed config=config_custom.txt model=model_top3.txt

```

## 3. Daftar Kombinasi Model GA (`M01` – `M16`)

Kode **`Mxx`** (`M01` hingga `M16`) merepresentasikan 16 kombinasi arsitektur *Genetic Algorithm* ($2^4$ perkalian kartesian) dengan format penamaan:
`M<nomor>_<Representasi Kromosom>_<Parent Selection>_<Crossover>_<Mutation>`

| Kode | Nama Lengkap Model | Representasi Kromosom | Parent Selection | Crossover | Mutation |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`M01`** | `M01_CellState_Rank_Uniform_MultiReset` | `CellState` | `Rank` | `Uniform` | `MultiReset` |
| **`M02`** | `M02_CellState_Rank_Uniform_SingleTweak` | `CellState` | `Rank` | `Uniform` | `SingleTweak` |
| **`M03`** | `M03_CellState_Rank_Block_MultiReset` | `CellState` | `Rank` | `Block` | `MultiReset` |
| **`M04`** | `M04_CellState_Rank_Block_SingleTweak` | `CellState` | `Rank` | `Block` | `SingleTweak` |
| **`M05`** | `M05_CellState_Tournament4_Uniform_MultiReset` | `CellState` | `Tournament4` | `Uniform` | `MultiReset` |
| **`M06`** | `M06_CellState_Tournament4_Uniform_SingleTweak` | `CellState` | `Tournament4` | `Uniform` | `SingleTweak` |
| **`M07`** | `M07_CellState_Tournament4_Block_MultiReset` | `CellState` | `Tournament4` | `Block` | `MultiReset` |
| **`M08`** | `M08_CellState_Tournament4_Block_SingleTweak` | `CellState` | `Tournament4` | `Block` | `SingleTweak` |
| **`M09`** | `M09_Anchor_Rank_Uniform_MultiReset` | `Anchor` | `Rank` | `Uniform` | `MultiReset` |
| **`M10`** | `M10_Anchor_Rank_Uniform_SingleTweak` | `Anchor` | `Rank` | `Uniform` | `SingleTweak` |
| **`M11`** | `M11_Anchor_Rank_Block_MultiReset` | `Anchor` | `Rank` | `Block` | `MultiReset` |
| **`M12`** | `M12_Anchor_Rank_Block_SingleTweak` | `Anchor` | `Rank` | `Block` | `SingleTweak` |
| **`M13`** | `M13_Anchor_Tournament4_Uniform_MultiReset` | `Anchor` | `Tournament4` | `Uniform` | `MultiReset` |
| **`M14`** | `M14_Anchor_Tournament4_Uniform_SingleTweak` | `Anchor` | `Tournament4` | `Uniform` | `SingleTweak` |
| **`M15`** | `M15_Anchor_Tournament4_Block_MultiReset` | `Anchor` | `Tournament4` | `Block` | `MultiReset` |
| **`M16`** | `M16_Anchor_Tournament4_Block_SingleTweak` | `Anchor` | `Tournament4` | `Block` | `SingleTweak` |

**Keterangan Komponen:**
* **Representasi Kromosom:** `CellState` (encoding setiap sel grid secara langsung: `.`, `O`, `-`, `|`) vs `Anchor` (encoding pasangan kepala lingkaran `O` beserta arah tangkainya).
* **Parent Selection:** `Rank` (*Rank-based Selection*) vs `Tournament4` (*Tournament Selection* ukuran $k=4$).
* **Crossover:** `Uniform` (*Uniform Crossover* per gen) vs `Block` (*2D Sub-grid Block Crossover*).
* **Mutation:** `MultiReset` (*Multi-Cell Random Reset* pada beberapa gen sekaligus) vs `SingleTweak` (*Single-Point Tweak* pada 1 titik gen).

## 4. Ekspektasi Input & Output (I/O)

### Input

1. **`config.txt`**:

   ```
   population_size=100
   crossover_rate=0.80
   mutation_rate=0.05
   elitism_rate=0.20
   ```

2. **`model.txt`**:

   * Mendukung nilai `all` (menjalankan semua 16 model `M01`–`M16`), ID pendek (`M09`, `M9`, `9`), maupun nama lengkap (`M09_Anchor_Rank_Uniform_MultiReset`), dipisahkan baris baru, spasi, atau koma. Komentar diawali `#` atau `//`.

   ```
   # Tulis 'all' untuk semua 16 model, atau pilih kode model tertentu:
   M09
   M11
   M15
   ```

3. **`board/n{ukuran}_{kesulitan}_{nomor}.txt`** (contoh: `n10_normal_02.txt`):

   * **Baris 1**: Ukuran grid $N$ (`6`, `10`, `15`, atau `20`).

   * $N$ **baris berikutnya**: Karakter papan awal (`.` = kosong, `O` = lingkaran, `-` = garis horizontal, `|` = garis vertikal).

   ```
   6
   ......
   ...O..
   |....O
   .|....
   ......
   ....-.
   ```

### Output (Folder `output/` & Konsol)

1. **`output/solusi_<case_id>.txt`**:

   * **Baris 1**: `<jumlah_lollipop> <best_cost>` (5 angka di belakang koma; `0.00000` = solusi valid).

   * $L$ **baris berikutnya**: Koordinat 1-based `<baris> <kolom> <arah_tangkai>` (`UP`, `DOWN`, `LEFT`, `RIGHT`) dengan `(1, 1)` sebagai pojok kiri atas, diikuti visualisasi grid solusi.

   ```
   14 0.00000
   1 2 RIGHT
   1 5 DOWN
   ...
   ```

2. **`output/hasil_eksperimen.csv`**:

   * Log lengkap setiap *run* berisi kolom: `case_id`, `grid_size`, `difficulty`, `case_num`, `model_id`, `model_code`, `chromosome_type`, `selection`, `crossover`, `mutation`, `pop_size`, `crossover_rate`, `mutation_rate`, `elitism_rate`, `eval_budget`, `seed_index`, `seed_value`, `lollipops_placed`, `best_cost`, `best_fitness`, `solved`, `evaluations_used`, `generations_run`, dan `elapsed_ms`.

3. **Ringkasan Konsol**:

   * Menampilkan tabel ringkasan per *test case*, tabel **Peringkat Kombinasi Model** (diurutkan berdasarkan prioritas `Solve Rate` tertinggi lalu `Mean Cost` terendah, lengkap dengan `Best Cost`, `Std Dev`, `Avg Evals`, dan `Avg Time`), serta tabel **Evaluasi Rata-Rata per Komponen Operator**.