package com.motionme.storage

import java.io.InputStream
import java.nio.file.Path
import java.time.Duration

interface ObjectStorage {
    fun put(key: String, contentType: String, input: InputStream, length: Long)
    /** [downloadName] forca Content-Disposition: attachment (o telemovel guarda o ficheiro em vez de o abrir). */
    fun presignGet(key: String, ttl: Duration, downloadName: String? = null): String
    /** Copia o objeto para um ficheiro local (o worker de export le o video final daqui). */
    fun download(key: String, sink: Path)
    /** Apaga o objeto (RGPD art. 17). Idempotente: chave inexistente nao e erro. */
    fun delete(key: String)
    /** Lanca excecao se o bucket estiver inacessivel. Usado no health check. */
    fun ping()
}
