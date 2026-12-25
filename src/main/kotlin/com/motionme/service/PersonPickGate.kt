package com.motionme.service

import com.motionme.provider.VideoProvider
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component

/**
 * Interruptor unico da "escolha de pessoa": so existe quando o motor esta ligado (PERSON_PICK_ENGINE: FAL por defeito,
 * MAGICHOUR com chave, ou OFF) E o preco do CHARACTER_REPLACE foi ATIVADO pelo fundador (dinheiro = validacao humana,
 * ver V33/V35). Qualquer um a faltar = o ecra nao a oferece, a API nao devolve pessoas e o backend recusa o pedido.
 * O preco inativo e o travao que importa: ter motor nao liga nada.
 */
@Component
class PersonPickGate(private val jdbc: JdbcClient, private val provider: VideoProvider) {
    /** Quantas pessoas do mesmo video o motor ligado troca de uma vez (cada uma com a sua foto). */
    fun maxPeople(): Int = provider.maxPersonReplacements

    fun enabled(): Boolean =
        provider.supportsPersonPick &&
            jdbc.sql("SELECT 1 FROM job_prices WHERE job_type = 'CHARACTER_REPLACE' AND active").query().listOfRows().isNotEmpty()

    /** Moedas por linha de preco ATIVA da escolha de pessoa (curta e longa). Vazio = interruptor desligado. */
    fun activePrices(): Map<String, Int> =
        if (!enabled()) emptyMap()
        else jdbc.sql("SELECT job_type, coins FROM job_prices WHERE active AND job_type IN ('CHARACTER_REPLACE', '${PersonPickPrice.LONG}')")
            .query { rs, _ -> rs.getString(1) to rs.getInt(2) }.list().toMap()
}
