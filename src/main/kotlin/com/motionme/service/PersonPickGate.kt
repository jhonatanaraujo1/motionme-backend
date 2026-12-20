package com.motionme.service

import com.motionme.provider.VideoProvider
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component

/**
 * Interruptor unico da "escolha de pessoa": so existe quando o fornecedor sabe fazer (chave da Magic Hour presente) E o
 * preco do CHARACTER_REPLACE foi ATIVADO pelo fundador (dinheiro = validacao humana, ver V33). Qualquer um a faltar =
 * o ecra nao a oferece, a API nao devolve pessoas e o backend recusa o pedido. Nada muda para quem ja usa o produto.
 */
@Component
class PersonPickGate(private val jdbc: JdbcClient, private val provider: VideoProvider) {
    fun enabled(): Boolean =
        provider.supportsPersonPick &&
            jdbc.sql("SELECT 1 FROM job_prices WHERE job_type = 'CHARACTER_REPLACE' AND active").query().listOfRows().isNotEmpty()
}
