package com.motionme.media

import java.nio.file.Path

/**
 * Queima a marca MotionMe num video. Interface propria para os testes de arquivo nao precisarem de ffmpeg
 * (o `VideoExporter` e a implementacao real; o teste do ffmpeg em si e o `WatermarkTest`).
 */
fun interface VideoStamper {
    /** Escreve em [dst] o video [src] com a marca. Lanca IOException se falhar (o arquivo repete depois). */
    fun stamp(src: Path, dst: Path)
}
