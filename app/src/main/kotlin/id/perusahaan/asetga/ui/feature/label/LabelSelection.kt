package id.perusahaan.asetga.ui.feature.label


/** Daftar aset yang akan dibuatkan label QR (bisa ribuan, jadi tidak dikirim lewat argumen navigasi). */
class LabelSelection() {
    @Volatile var assetIds: List<String> = emptyList()
}
