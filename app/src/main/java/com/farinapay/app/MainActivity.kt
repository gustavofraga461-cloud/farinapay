package com.farinapay.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.UUID

private val Bg = Color(0xFF101114)
private val Panel = Color(0xFF1A1C20)
private val Red = Color(0xFFC8263A)
private val Green = Color(0xFF4CB782)
private val Purple = Color(0xFF9CA3AF)
private val Muted = Color(0xFF9C9CA8)
val money = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
val dateFmt = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
fun parseDate(s: String) = runCatching { LocalDate.parse(s.trim(), dateFmt) }.getOrNull()
/** Aceita 1.234,56 / 120,50 / 120.50 */
fun parseMoney(s: String): Double? {
    val t = s.replace("R$", "").trim()
    val n = if (',' in t) t.replace(".", "").replace(',', '.')
        else if (Regex("\\d{1,3}(\\.\\d{3})+").matches(t)) t.replace(".", "") else t
    return n.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
}

data class Entry(val id: String = UUID.randomUUID().toString(), val title: String = "", val amount: Double = 0.0,
    val type: String = "expense", val due: String = "", val paid: Boolean = false, val createdBy: String = "Membro",
    val created: Long = 0L, val group: String = "")

data class MonthlyClosure(
    val period: String = "",
    val income: Double = 0.0,
    val expenses: Double = 0.0,
    val pending: Double = 0.0,
    val incomeCount: Int = 0,
    val expenseCount: Int = 0,
    val pendingCount: Int = 0,
    val closedAt: Long = 0L
)

private val LocalEdit = staticCompositionLocalOf<(Entry) -> Unit> { {} }

val Entry.signed get() = when { type == "income" -> amount; type == "bill" && !paid -> 0.0; else -> -amount }
val Entry.pending get() = type == "bill" && !paid

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Red, onPrimary = Color.White, background = Bg,
                surface = Panel, onSurface = Color.White)) { FarinaPay() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FarinaPay() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("farina_pay_local", Context.MODE_PRIVATE) }
    var entries by remember {
        mutableStateOf(runCatching {
            Gson().fromJson<List<Entry>>(prefs.getString("entries", "[]"), object : TypeToken<List<Entry>>() {}.type)
        }.getOrNull() ?: emptyList())
    }
    fun save(list: List<Entry>) {
        entries = list
        prefs.edit().putString("entries", Gson().toJson(list)).apply()
    }

    var closures by remember {
        mutableStateOf(runCatching {
            Gson().fromJson<List<MonthlyClosure>>(
                prefs.getString("monthly_closures", "[]"),
                object : TypeToken<List<MonthlyClosure>>() {}.type
            )
        }.getOrNull() ?: emptyList())
    }

    val defaultCycleStart = remember {
        java.time.YearMonth.now().atDay(1)
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant().toEpochMilli()
    }
    var cycleStart by remember {
        mutableStateOf(prefs.getLong("cycle_start", defaultCycleStart))
    }

    fun closeCurrentCycle() {
        val now = System.currentTimeMillis()
        val zone = java.time.ZoneId.systemDefault()

        val current = entries.filter { e ->
            e.created >= cycleStart ||
                (e.created == 0L && e.date?.atStartOfDay(zone)
                    ?.toInstant()?.toEpochMilli()?.let { it >= cycleStart } == true)
        }

        val incomes = current.filter { it.type == "income" }
        val expenses = current.filter {
            it.type == "expense" || (it.type == "bill" && it.paid)
        }
        val pending = entries.filter { it.pending }

        val start = java.time.Instant.ofEpochMilli(cycleStart)
            .atZone(zone).toLocalDate()
        val end = java.time.Instant.ofEpochMilli(now)
            .atZone(zone).toLocalDate()

        val snapshot = MonthlyClosure(
            period = "${start.format(dateFmt)} até ${end.format(dateFmt)}",
            income = incomes.sumOf { it.amount },
            expenses = expenses.sumOf { it.amount },
            pending = pending.sumOf { it.amount },
            incomeCount = incomes.size,
            expenseCount = expenses.size,
            pendingCount = pending.size,
            closedAt = now
        )

        closures = closures + snapshot
        prefs.edit()
            .putString("monthly_closures", Gson().toJson(closures))
            .putLong("cycle_start", now)
            .apply()

        cycleStart = now
    }

    fun pay(e: Entry) = save(entries.map {
        if (it.id == e.id) it.copy(paid = true, created = System.currentTimeMillis()) else it
    })

    var tab by rememberSaveable { mutableStateOf("Início") }
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Entry?>(null) }
    var deleting by remember { mutableStateOf<Entry?>(null) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        Reminders.schedule(context)
        if (android.os.Build.VERSION.SDK_INT >= 33) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    BackHandler(tab != "Início") { tab = "Início" }

    CompositionLocalProvider(LocalEdit provides { editing = it }) {
    Scaffold(containerColor = Bg, bottomBar = {
        NavigationBar(containerColor = Panel) {
            listOf("Início" to Icons.Default.Home, "Transações" to Icons.Default.SwapVert,
                "Parcelas" to Icons.Default.CreditCard, "Histórico" to Icons.Default.History,
                "IA" to Icons.Default.SmartToy).forEach { (name, icon) ->
                NavigationBarItem(selected = tab == name, onClick = { tab = name }, icon = { Icon(icon, null) },
                    label = { Text(name) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Red,
                        selectedTextColor = Red, indicatorColor = Red.copy(alpha = .15f),
                        unselectedIconColor = Muted, unselectedTextColor = Muted))
            }
        }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_logo), "Farina Pay",
                    Modifier.size(48.dp).clip(CircleShape).background(Color.Black).border(2.dp, Red, CircleShape))
                Spacer(Modifier.width(10.dp))
                Text("Farina ", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal, color = Color.White)
                Text(if (tab == "IA") "Pay IA" else "Pay", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Normal, color = Red)
            }
            when (tab) {
                "Início" -> Home(entries, { adding = it }, { tab = "Contas" }, ::pay, cycleStart) {
                    tab = "Histórico"
                }
                "Contas" -> Bills(entries, { adding = "bill" }, ::pay)
                "Transações" -> Statement(entries)
                "Parcelas" -> Installments(entries, { adding = "bill" }, ::pay)
                "Histórico" -> MonthlyClosures(entries, closures, ::closeCurrentCycle)
                else -> Chat(entries)
            }
        }
    }
    }
    adding?.let { kind -> AddDialog(kind, null, { adding = null }) { save(entries + it); adding = null } }
    editing?.let { old ->
        AddDialog(old.type, old, { editing = null }, { deleting = old; editing = null }) { new ->
            save(entries.map { if (it.id == old.id) new.first() else it }); editing = null
        }
    }
    deleting?.let { e ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Excluir ${e.title}?") },
            confirmButton = { TextButton({ save(entries.filter { it.id != e.id }); deleting = null }) { Text("Excluir") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } })
    }
}

@Composable
private fun ColumnScope.Home(
    entries: List<Entry>,
    add: (String) -> Unit,
    bills: () -> Unit,
    pay: (Entry) -> Unit,
    cycleStart: Long,
    openHistory: () -> Unit
) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    val pending = entries.filter { it.pending }.sortedBy { parseDate(it.due) ?: LocalDate.MAX }
    val balance = entries.sumOf { it.signed }
    val month = entries.filter { it.created > System.currentTimeMillis() - 30L * 86_400_000 }.sumOf { it.signed }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Saldo atual", color = Muted, modifier = Modifier.weight(1f))
            IconButton({ hidden = !hidden }) { Icon(if (hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Mostrar ou ocultar saldo", tint = Muted) }
        }
        Text(if (hidden) "R$ ••••" else money.format(balance), fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = if (balance < 0) Red else Green)
        if (!hidden) Text("${if (month >= 0) "+" else ""}${money.format(month)} nos últimos 30 dias", color = Muted, fontSize = 12.sp)
        val points = entries.runningFold(0.0) { acc, e -> acc + e.signed }
        Canvas(Modifier.fillMaxWidth().height(48.dp).padding(top = 8.dp)) {
            if (hidden || points.size < 2) return@Canvas
            val min = points.min(); val range = (points.max() - min).takeIf { it > 0 } ?: 1.0
            val path = Path()
            points.forEachIndexed { i, v ->
                val x = size.width * i / (points.size - 1); val y = size.height * (1 - ((v - min) / range).toFloat())
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Green, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
    Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile("Adicionar\nreceita", Icons.Default.Add, Green) { add("income") }
        Tile("Adicionar\ndespesa", Icons.Default.Remove, Red) { add("expense") }
        Tile("Contas\na pagar", Icons.Default.CalendarMonth, Purple, bills)
    }
    val now = java.time.YearMonth.now()
    val zone = java.time.ZoneId.systemDefault()
    val inMonth = entries.filter { e ->
        !e.pending && (
            e.created >= cycleStart ||
            (e.created == 0L && e.date?.atStartOfDay(zone)
                ?.toInstant()?.toEpochMilli()?.let { it >= cycleStart } == true)
        )
    }
    val got = inMonth.filter { it.type == "income" }.sumOf { it.amount }
    val out = inMonth.filter { it.type != "income" }.sumOf { it.amount }
    val late = pending.count { parseDate(it.due)?.isBefore(LocalDate.now()) == true }
    if (!hidden) Text("Mês: receitas ${money.format(got)} · despesas ${money.format(out)}\nResultado ${money.format(got - out)} · atrasadas: $late", color = Muted, fontSize = 13.sp)
    OutlinedButton(
        onClick = openHistory,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    ) {
        Icon(Icons.Default.History, null)
        Spacer(Modifier.width(8.dp))
        Text("Fechamento e histórico mensal")
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Contas pendentes (${pending.size})", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(bills) { Text("Ver todas") }
    }
    EntryList(pending, "Nenhuma conta pendente.", pay)
}

@Composable
private fun RowScope.Tile(label: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = .18f))
        .border(1.dp, color.copy(alpha = .5f), RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = color)
        Text(label, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun Total(label: String, value: Double) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Muted); Text(money.format(value), color = Red, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ColumnScope.Bills(entries: List<Entry>, add: () -> Unit, pay: (Entry) -> Unit) {
    var filter by rememberSaveable { mutableStateOf("Todas") }
    val all = entries.filter { it.type == "bill" }.sortedBy { parseDate(it.due) ?: LocalDate.MAX }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Todas", "Pendentes", "Pagas").forEach { FilterChip(filter == it, { filter = it }, { Text(it) },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Red, selectedLabelColor = Color.White)) }
    }
    EntryList(all.filter { filter == "Todas" || it.paid == (filter == "Pagas") }, "Nenhuma conta aqui.", pay)
    Total("Total a pagar", all.filter { !it.paid }.sumOf { it.amount })
    Button(add, Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text("Adicionar conta") }
}

@Composable
private fun ColumnScope.EntryList(list: List<Entry>, empty: String, onPay: ((Entry) -> Unit)? = null, onDelete: ((Entry) -> Unit)? = null) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (list.isEmpty()) item { Text(empty, color = Muted) }
        items(list, key = { it.id }) { e ->
            val icon = when {
                e.title.contains("luz", true) || e.title.contains("energia", true) -> Icons.Default.Bolt
                e.title.contains("internet", true) -> Icons.Default.Wifi
                e.title.contains("carro", true) -> Icons.Default.DirectionsCar
                else -> Icons.Default.Receipt
            }
            val edit = LocalEdit.current
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Panel).clickable { edit(e) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = if (e.type == "income") Green else Muted)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(e.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                    val late = e.pending && parseDate(e.due)?.isBefore(LocalDate.now()) == true
                    val status = when {
                        e.type == "income" -> "Receita"
                        e.type == "expense" -> "Despesa"
                        e.paid -> "Paga"
                        late -> "Atrasada"
                        else -> "Pendente"
                    }
                    if (e.type == "bill" && e.paid) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFF173D30))
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF55D69A),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                " CONTA PAGA",
                                color = Color(0xFF75E0AC),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            if (e.due.isBlank()) status else "$status, ${if (e.type == "bill") "vence " else ""}${e.due}",
                            color = if (late) Red else Muted,
                            fontSize = 12.sp
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        money.format(e.amount),
                        color = if (e.type == "income") Green else if (e.paid && e.type == "bill") Color(0xFF75E0AC) else Red,
                        fontWeight = FontWeight.Bold
                    )
                    if (e.pending && onPay != null) {
                        Button(
                            onClick = { onPay(e) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Red,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp),
                            modifier = Modifier.padding(top = 5.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("PAGAR", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (onDelete != null) IconButton({ onDelete(e) }) { Icon(Icons.Default.Delete, "Excluir", tint = Muted) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Chat(entries: List<Entry>) {
    var question by rememberSaveable { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf(false to "Olá! Como posso ajudar nas suas finanças hoje?")) }
    fun ask(text: String) {
        if (text.isBlank()) return
        val reply = FinanceAi.answer(text, last, entries)
        last = text
        messages = messages + (true to text) + (false to reply)
        question = ""
    }
    LazyColumn(Modifier.weight(1f), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(messages.reversed()) { (mine, text) ->
            Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                Text(text, color = Color.White, modifier = Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(16.dp)).background(if (mine) Red else Panel).padding(12.dp))
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Qual meu saldo?", "Contas da semana", "Falta das parcelas", "Resumo").forEach { SuggestionChip({ ask(it) }, { Text(it) }) }
        TextButton({ messages = messages.take(1); last = "" }) { Text("Limpar") }
    }
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(question, { question = it }, Modifier.weight(1f), placeholder = { Text("Digite sua pergunta") })
        Spacer(Modifier.width(8.dp))
        FilledIconButton({ ask(question) }) { Icon(Icons.Default.Send, "Enviar") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDialog(kind: String, old: Entry?, close: () -> Unit, delete: (() -> Unit)? = null, save: (List<Entry>) -> Unit) {
    var title by rememberSaveable { mutableStateOf(old?.title ?: "") }
    var amount by rememberSaveable { mutableStateOf(old?.let { String.format(Locale("pt", "BR"), "%.2f", it.amount) } ?: "") }
    var due by rememberSaveable { mutableStateOf(old?.due ?: LocalDate.now().format(dateFmt)) }
    var times by rememberSaveable { mutableStateOf("1") }
    var calendar by remember { mutableStateOf(false) }
    val value = parseMoney(amount)
    val date = parseDate(due)
    val n = if (kind == "bill" && old == null) times.toIntOrNull() ?: 0 else 1
    val number = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    AlertDialog(onDismissRequest = close,
        title = { Text(if (old != null) "Detalhes" else when (kind) { "income" -> "Nova receita"; "bill" -> "Nova conta"; else -> "Nova despesa" }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Descrição") })
                OutlinedTextField(amount, { amount = it }, label = { Text(if (n > 1) "Valor de cada parcela" else "Valor") }, keyboardOptions = number)
                OutlinedButton({ calendar = true }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.CalendarMonth, null); Text("  " + (if (kind == "bill") "Vencimento: " else "Data: ") + due.ifBlank { "escolher" })
                }
                if (kind == "bill" && old == null) OutlinedTextField(times, { times = it }, label = { Text("Número de parcelas") }, keyboardOptions = number)
                if (delete != null) TextButton(delete) { Text("Excluir") }
            }
        },
        confirmButton = {
            TextButton({
                val group = UUID.randomUUID().toString()
                save(if (old != null) listOf(old.copy(title = title.trim(), amount = value!!, due = due)) else List(n) { i ->
                    Entry(title = if (n > 1) "${title.trim()} (${i + 1}/$n)" else title.trim(), amount = value!!, type = kind,
                        due = date?.plusMonths(i.toLong())?.format(dateFmt) ?: "", created = System.currentTimeMillis(), group = if (n > 1) group else "")
                })
            }, enabled = title.isNotBlank() && value != null && n in 1..120 && (date != null || old != null)) { Text("Salvar") }
        },
        dismissButton = { TextButton(close) { Text("Cancelar") } })
    if (calendar) {
        val state = rememberDatePickerState(date?.toEpochDay()?.times(86_400_000L))
        DatePickerDialog({ calendar = false }, confirmButton = {
            TextButton({ state.selectedDateMillis?.let { due = LocalDate.ofEpochDay(it / 86_400_000L).format(dateFmt) }; calendar = false }) { Text("OK") }
        }) { DatePicker(state) }
    }
}

@Composable
private fun ColumnScope.Statement(entries: List<Entry>) {
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Todas") }
    var byValue by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text("Pesquisar") }, singleLine = true)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Todas", "Receitas", "Despesas").forEach { FilterChip(filter == it, { filter = it }, { Text(it) }) }
        FilterChip(byValue, { byValue = !byValue }, { Text("Maior valor") })
    }
    val list = entries.filter { !it.pending && it.title.contains(search, true) &&
        (filter == "Todas" || (it.type == "income") == (filter == "Receitas")) }
    EntryList(if (byValue) list.sortedByDescending { it.amount } else list.sortedByDescending { it.date }, "Nada encontrado.")
}

@Composable
private fun ColumnScope.Installments(entries: List<Entry>, add: () -> Unit, pay: (Entry) -> Unit) {
    val groups = entries.filter { it.installment }
        .groupBy { it.group.ifEmpty { it.title.substringBeforeLast(" (") + it.title.substringAfterLast("/") } }.values.toList()
    Button(add, Modifier.fillMaxWidth()) { Text("Nova compra parcelada") }
    LazyColumn(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (groups.isEmpty()) item { Text("Nenhum parcelamento.", color = Muted) }
        items(groups) { g ->
            val open = g.filter { it.pending }.sortedBy { parseDate(it.due) }
            val paid = g.size - open.size
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Panel).padding(14.dp)) {
                Text(g.first().title.substringBeforeLast(" ("), color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Total ${money.format(g.sumOf { it.amount })} · $paid de ${g.size} pagas · restam ${open.size}", color = Muted, fontSize = 13.sp)
                LinearProgressIndicator({ paid.toFloat() / g.size }, Modifier.fillMaxWidth().padding(vertical = 8.dp))
                open.firstOrNull()?.let {
                    Text("Próxima: ${money.format(it.amount)} em ${it.due}", color = Muted, fontSize = 13.sp)
                    TextButton({ pay(it) }) { Text("Pagar próxima") }
                }
            }
        }
    }
}


@Composable
private fun ColumnScope.MonthlyClosures(
    entries: List<Entry>,
    closures: List<MonthlyClosure>,
    onClose: () -> Unit
) {
    var confirm by remember { mutableStateOf(false) }

    Text("Fechamento mensal", color = Color.White,
        fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Text("Acompanhe e arquive seus ciclos financeiros.", color = Muted)

    val pending = entries.filter { it.pending }

    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp)
            .clip(RoundedCornerShape(16.dp)).background(Panel).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Contas pendentes", color = Muted)
        Text(
            "${pending.size} contas · ${money.format(pending.sumOf { it.amount })}",
            color = Color.White, fontWeight = FontWeight.Bold
        )
        Text(
            "As contas pendentes continuarão disponíveis após o fechamento.",
            color = Muted, fontSize = 12.sp
        )
    }

    Button(
        onClick = { confirm = true },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = Green)
    ) {
        Icon(Icons.Default.Archive, null)
        Spacer(Modifier.width(8.dp))
        Text("FINALIZAR CICLO")
    }

    Text("Histórico de fechamentos", color = Color.White,
        fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp))

    LazyColumn(
        Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (closures.isEmpty()) {
            item { Text("Nenhum fechamento realizado.", color = Muted) }
        }

        items(closures.sortedByDescending { it.closedAt }) { item ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(Panel).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(item.period, color = Color.White, fontWeight = FontWeight.Bold)

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Receitas (${item.incomeCount})", color = Muted)
                    Text(money.format(item.income), color = Green)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Despesas (${item.expenseCount})", color = Muted)
                    Text(money.format(item.expenses), color = Red)
                }
                Divider(color = Muted.copy(alpha = .25f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Resultado", color = Color.White, fontWeight = FontWeight.Bold)
                    val result = item.income - item.expenses
                    Text(
                        money.format(result),
                        color = if (result >= 0) Green else Red,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    "Pendentes: ${item.pendingCount} · ${money.format(item.pending)}",
                    color = Muted, fontSize = 12.sp
                )
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Finalizar ciclo financeiro?") },
            text = {
                Text(
                    "O resumo será arquivado e um novo ciclo começará. " +
                    "Receitas, despesas, parcelas e contas não serão apagadas. " +
                    "O saldo geral continuará preservado."
                )
            },
            confirmButton = {
                TextButton({
                    onClose()
                    confirm = false
                }) { Text("Confirmar fechamento") }
            },
            dismissButton = {
                TextButton({ confirm = false }) { Text("Cancelar") }
            }
        )
    }
}
