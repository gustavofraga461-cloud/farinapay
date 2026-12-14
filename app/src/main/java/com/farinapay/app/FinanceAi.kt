package com.farinapay.app

import java.text.Normalizer
import java.time.*

/** Data efetiva: contas usam o momento do pagamento; o resto, a data informada. */
val Entry.date: LocalDate? get() {
    val saved = if (created > 0) Instant.ofEpochMilli(created).atZone(ZoneId.systemDefault()).toLocalDate() else null
    return if (type == "bill") saved else parseDate(due) ?: saved
}
val Entry.installment get() = Regex("\\((\\d+)/(\\d+)\\)$").containsMatchIn(title)

/** Interpretação offline, separada da tela e do armazenamento. */
object FinanceAi {
    private val months = listOf("janeiro","fevereiro","marco","abril","maio","junho","julho","agosto","setembro","outubro","novembro","dezembro")
    private fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
    private fun values(q: String) = Regex("(?:r\\$\\s*)?(\\d[\\d.,]*\\d|\\d)(\\s*mil\\b)?").findAll(q)
        .mapNotNull { m -> parseMoney(m.groupValues[1].trimEnd('.', ','))?.times(if (m.groupValues[2].isBlank()) 1 else 1000) }.toList()
    private fun f(v: Double) = money.format(v)
    private fun lines(l: List<Entry>) = l.take(8).joinToString("\n") { "• ${it.title}: ${f(it.amount)} ${it.due}" }
    private fun total(l: List<Entry>) = l.sumOf { it.amount }

    fun answer(question: String, previous: String, all: List<Entry>): String {
        var q = norm(question)
        if (q.startsWith("e ") && previous.isNotBlank()) {
            val old = norm(previous).replace(Regex("hoje|semana|mes passado|este mes|neste mes|${months.joinToString("|")}"), "")
            q = "$old $q"
        }
        fun has(vararg w: String) = w.any { it in q }
        if (all.isEmpty() && values(q).size < 2) return "Ainda não há movimentações cadastradas."
        val today = LocalDate.now()
        val now = YearMonth.from(today)
        val named = months.indexOfFirst { Regex("\\b$it\\b").containsMatchIn(q) }
        val month = when {
            has("mes passado") -> now.minusMonths(1)
            named >= 0 -> YearMonth.of(if (named + 1 > now.monthValue) now.year - 1 else now.year, named + 1)
            has("este mes", "neste mes", "do mes", "esse mes") -> now
            else -> null
        }
        val period = when { has("hoje") -> "hoje"; month != null -> "em ${months[month.monthValue - 1]}/${month.year}"; else -> "em todo o histórico" }
        fun inPeriod(e: Entry) = when { has("hoje") -> e.date == today; month != null -> e.date?.let { YearMonth.from(it) } == month; else -> true }
        val balance = all.sumOf { it.signed }
        val pending = all.filter { it.pending }.sortedBy { parseDate(it.due) ?: LocalDate.MAX }
        val income = all.filter { it.type == "income" && inPeriod(it) }
        val spent = all.filter { it.type != "income" && !it.pending && inPeriod(it) }
        val nums = values(q)
        return when {
            has("tenho") && has("conta") && nums.size >= 2 -> "${f(nums[0])} − ${f(nums.drop(1).sum())} = ${f(nums[0] - nums.drop(1).sum())}."
            has("se eu", "simul", "se gastar", "se receber") && nums.isNotEmpty() -> {
                val v = if (has("receber", "ganhar")) nums[0] else -nums[0]
                "Saldo atual ${f(balance)} ${if (v < 0) "−" else "+"} ${f(nums[0])} = ${f(balance + v)}.\nDescontando ${f(total(pending))} pendentes: ${f(balance + v - total(pending))}."
            }
            has("de quem", "quem me") -> all.filter { it.type == "income" && (nums.isEmpty() || it.amount == nums[0]) }
                .let { if (it.isEmpty()) "Não encontrei receita com esse valor." else "Pelo nome cadastrado:\n${lines(it)}" }
            has("atrasad", "vencid") -> pending.filter { parseDate(it.due)?.isBefore(today) == true }
                .let { if (it.isEmpty()) "Nenhuma conta atrasada." else "Atrasadas: ${f(total(it))}\n${lines(it)}" }
            has("semana", "vence") -> pending.filter { e -> parseDate(e.due)?.let { !it.isAfter(today.plusDays(7)) } == true }
                .let { if (it.isEmpty()) "Nada vence nos próximos 7 dias." else "Até ${today.plusDays(7).format(dateFmt)} (inclui atrasadas): ${f(total(it))}\n${lines(it)}" }
            has("parcela") -> pending.filter { it.installment }.let { "Faltam ${it.size} parcelas, total de ${f(total(it))}.\n${lines(it)}" }
            has("priori") -> if (pending.isEmpty()) "Não há contas pendentes." else "Por vencimento:\n${lines(pending)}"
            has("sobra", "reserv", "guardar", "depois de pagar") -> "Saldo ${f(balance)} − pendentes ${f(total(pending))} = ${f(balance - total(pending))}. Considera só o que está cadastrado."
            has("compar") -> listOf(now.minusMonths(1), now).joinToString("\n") { m ->
                "${months[m.monthValue - 1]}: gastos ${f(total(all.filter { it.type != "income" && !it.pending && it.date?.let { d -> YearMonth.from(d) } == m }))}" }
            has("media") -> if (spent.isEmpty()) "Não há gastos $period." else "Média por gasto $period: ${f(total(spent) / spent.size)} (${f(total(spent))} ÷ ${spent.size})."
            has("maior") -> spent.maxByOrNull { it.amount }?.let { "Maior despesa $period: ${it.title}, ${f(it.amount)}." } ?: "Não há despesas $period."
            has("ultim", "recente", "moviment", "extrato") -> lines(all.filter { !it.pending }.sortedByDescending { it.date }).ifEmpty { "Sem movimentações pagas." }
            has("receb", "receita", "ganh", "entrou") -> "Receitas $period: ${f(total(income))} em ${income.size} lançamentos."
            has("gast", "despesa", "saiu") -> "Gastos pagos $period: ${f(total(spent))} em ${spent.size} lançamentos."
            has("pagar", "devo", "pendente", "compromisso") -> "A pagar: ${f(total(pending))} em ${pending.size} contas.\n${lines(pending)}"
            has("saldo", "quanto tenho", "disponivel") -> "Saldo: ${f(balance)} (receitas menos pagamentos; pendentes não descontadas)."
            has("resumo") -> "Resumo $period\nReceitas: ${f(total(income))}\nGastos: ${f(total(spent))}\nResultado: ${f(total(income) - total(spent))}\nA pagar: ${f(total(pending))}"
            else -> "Não entendi. Pergunte sobre saldo, receitas, gastos, contas, parcelas ou uma simulação."
        }
    }
}
