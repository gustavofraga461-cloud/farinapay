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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.UUID

private val Bg = Color(0xFF0A0A0D)
private val Panel = Color(0xFF17171C)
private val PanelRaised = Color(0xFF202027)
private val Red = Color(0xFFFF2948)
private val Green = Color(0xFF35D995)
private val Purple = Color(0xFFB18AFF)
private val Muted = Color(0xFFA3A3AE)
private val BorderSoft = Color(0xFF303039)
private val money = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
private val dateFmt = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
private fun parseDate(s: String) = runCatching { LocalDate.parse(s.trim(), dateFmt) }.getOrNull()
/** Aceita 1.234,56 / 120,50 / 120.50 */
private fun parseMoney(s: String): Double? {
    val t = s.replace("R$", "").trim()
    val n = if (',' in t) t.replace(".", "").replace(',', '.')
        else if (Regex("\\d{1,3}(\\.\\d{3})+").matches(t)) t.replace(".", "") else t
    return n.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
}

data class Entry(val id: String = UUID.randomUUID().toString(), val title: String = "", val amount: Double = 0.0,
    val type: String = "expense", val due: String = "", val paid: Boolean = false, val createdBy: String = "Membro",
    val created: Long = 0L)

private val Entry.signed get() = when { type == "income" -> amount; type == "bill" && !paid -> 0.0; else -> -amount }
private val Entry.pending get() = type == "bill" && !paid

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Red, onPrimary = Color.White,
                secondary = Purple, background = Bg, surface = Panel,
                surfaceVariant = PanelRaised, onSurface = Color.White,
                onBackground = Color.White, outline = BorderSoft)) { FarinaPay() }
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
    fun save(list: List<Entry>) { entries = list; prefs.edit().putString("entries", Gson().toJson(list)).apply() }
    fun pay(e: Entry) = save(entries.map { if (it.id == e.id) it.copy(paid = true, created = System.currentTimeMillis()) else it })

    var tab by rememberSaveable { mutableStateOf("Início") }
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Entry?>(null) }
    BackHandler(tab != "Início") { tab = "Início" }

    Scaffold(containerColor = Bg, bottomBar = {
        NavigationBar(containerColor = Color(0xFF141419), tonalElevation = 0.dp) {
            listOf("Início" to Icons.Default.Home, "Transações" to Icons.Default.SwapVert,
                "Parcelas" to Icons.Default.CreditCard, "IA" to Icons.Default.SmartToy).forEach { (name, icon) ->
                NavigationBarItem(selected = tab == name, onClick = { tab = name }, icon = { Icon(icon, null) },
                    label = { Text(name) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Red,
                        selectedTextColor = Red, indicatorColor = Red.copy(alpha = .15f),
                        unselectedIconColor = Muted, unselectedTextColor = Muted))
            }
        }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_logo), "Farina Pay",
                    Modifier.size(50.dp).clip(CircleShape).background(Color.Black).border(1.5.dp, Red.copy(alpha = .9f), CircleShape))
                Spacer(Modifier.width(10.dp))
                Text("Farina ", fontSize = 22.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, color = Color.White)
                Text(if (tab == "IA") "Pay IA" else "Pay", fontSize = 22.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, color = Red)
            }
            when (tab) {
                "Início" -> Home(entries, { adding = it }, { tab = "Contas" }, ::pay)
                "Contas" -> Bills(entries, { adding = "bill" }, ::pay)
                "Transações" -> EntryList(entries.filter { !it.pending }.reversed(), "Nenhuma transação ainda.", onDelete = { deleting = it })
                "Parcelas" -> {
                    val parts = entries.filter { it.title.contains(Regex("parcela|\\(\\d+/\\d+\\)", RegexOption.IGNORE_CASE)) }
                    Total("Falta pagar em parcelas", parts.filter { it.pending }.sumOf { it.amount })
                    Button({ adding = "bill" }, Modifier.fillMaxWidth().padding(vertical = 8.dp).height(52.dp),
                        shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Red)) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Nova compra parcelada")
                    }
                    EntryList(parts, "Nenhuma parcela. Crie uma compra informando o número de parcelas.", ::pay) { deleting = it }
                }
                else -> Chat(entries)
            }
        }
    }
    adding?.let { kind -> AddDialog(kind, { adding = null }) { save(entries + it); adding = null } }
    deleting?.let { e ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Excluir ${e.title}?") },
            confirmButton = { TextButton({ save(entries.filter { it.id != e.id }); deleting = null }) { Text("Excluir") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } })
    }
}

@Composable
private fun ColumnScope.Home(entries: List<Entry>, add: (String) -> Unit, bills: () -> Unit, pay: (Entry) -> Unit) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    val pending = entries.filter { it.pending }.sortedBy { parseDate(it.due) ?: LocalDate.MAX }
    val balance = entries.sumOf { it.signed }
    val month = entries.filter { it.created > System.currentTimeMillis() - 30L * 86_400_000 }.sumOf { it.signed }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF25252D), Color(0xFF15151A))))
        .border(1.dp, Color.White.copy(alpha = .07f), RoundedCornerShape(26.dp)).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SALDO TOTAL", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(9.dp))
                Text(if (hidden) "R$ ••••••" else money.format(balance), fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold, color = if (balance < 0) Red else Green)
            }
            Surface(shape = CircleShape, color = Color.White.copy(alpha = .07f)) {
                IconButton({ hidden = !hidden }) {
                    Icon(if (hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        "Mostrar ou ocultar saldo", tint = Color.White.copy(alpha = .85f))
                }
            }
        }
        if (!hidden) Text("${if (month >= 0) "+" else ""}${money.format(month)} nos últimos 30 dias",
            color = Muted, fontSize = 12.sp)
        val points = entries.runningFold(0.0) { acc, e -> acc + e.signed }
        Canvas(Modifier.fillMaxWidth().height(42.dp).padding(top = 8.dp)) {
            if (hidden || points.size < 2) return@Canvas
            val min = points.min(); val range = (points.max() - min).takeIf { it > 0 } ?: 1.0
            val path = Path()
            points.forEachIndexed { i, v ->
                val x = size.width * i / (points.size - 1)
                val y = size.height * (1 - ((v - min) / range).toFloat())
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Green, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile("Receita", "Adicionar entrada", Icons.Default.Add, Green) { add("income") }
        Tile("Despesa", "Adicionar saída", Icons.Default.Remove, Red) { add("expense") }
        Tile("Contas", "Organizar", Icons.Default.CalendarMonth, Purple, bills)
    }
    Spacer(Modifier.height(20.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Contas pendentes", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("${pending.size} em aberto", color = Muted, fontSize = 12.sp)
        }
        TextButton(bills) { Text("Ver todas", color = Red, fontWeight = FontWeight.SemiBold) }
    }
    EntryList(pending, "Tudo em dia! Nenhuma conta pendente.", pay)
}

@Composable
private fun RowScope.Tile(title: String, subtitle: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(19.dp))
        .background(color.copy(alpha = .10f)).border(1.dp, color.copy(alpha = .28f), RoundedCornerShape(19.dp))
        .clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(color.copy(alpha = .16f)),
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = color, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.height(8.dp))
        Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun Total(label: String, value: Double) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).border(1.dp, BorderSoft, RoundedCornerShape(20.dp)).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Muted); Text(money.format(value), color = Red, fontSize = 28.sp, fontWeight = FontWeight.Black)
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
    Button(add, Modifier.fillMaxWidth().padding(vertical = 10.dp).height(54.dp),
        shape = RoundedCornerShape(17.dp), colors = ButtonDefaults.buttonColors(containerColor = Red)) {
        Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Adicionar conta", fontWeight = FontWeight.Bold)
    }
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
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).border(1.dp, BorderSoft.copy(alpha = .65f), RoundedCornerShape(18.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = if (e.type == "income") Green else Color(0xFFFFB020))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(e.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                    val late = e.pending && parseDate(e.due)?.isBefore(LocalDate.now()) == true
                    val status = when { e.type == "income" -> "Receita"; e.type == "expense" -> "Despesa"; e.paid -> "Paga"; late -> "Atrasada"; else -> "Pendente" }
                    Text(if (e.due.isBlank()) status else "$status, vence ${e.due}", color = if (late) Red else Muted, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(money.format(e.amount), color = if (e.type == "income") Green else Red, fontWeight = FontWeight.Bold)
                    if (e.pending && onPay != null) TextButton({ onPay(e) }) { Text("Pagar") }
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
    var messages by remember { mutableStateOf(listOf(false to "Olá! Como posso ajudar nas suas finanças hoje?")) }
    fun ask(text: String) {
        if (text.isBlank()) return
        val q = text.lowercase()
        val pending = entries.filter { it.pending }
        val today = LocalDate.now()
        val reply = when {
            "saldo" in q -> "Seu saldo atual é ${money.format(entries.sumOf { it.signed })}."
            "semana" in q -> pending.filter { e -> parseDate(e.due)?.let { !it.isAfter(today.plusDays(7)) } == true }
                .joinToString("\n") { "${it.title}: ${money.format(it.amount)} (${it.due})" }.ifEmpty { "Nenhuma conta atrasada ou vencendo nos próximos 7 dias." }
            "parcela" in q -> "Falta pagar ${money.format(pending.filter { Regex("\\(\\d+/\\d+\\)|parcela").containsMatchIn(it.title.lowercase()) }.sumOf { it.amount })} em parcelas."
            "resumo" in q -> "Total registrado\nReceitas: ${money.format(entries.filter { it.type == "income" }.sumOf { it.amount })}\nPagamentos: ${money.format(-entries.sumOf { minOf(it.signed, 0.0) })}\nA pagar: ${money.format(pending.sumOf { it.amount })}"
            else -> "Ainda respondo só sobre saldo, contas da semana, parcelas e resumo."
        }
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
    }
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(question, { question = it }, Modifier.weight(1f), placeholder = { Text("Digite sua pergunta") })
        Spacer(Modifier.width(8.dp))
        FilledIconButton({ ask(question) }) { Icon(Icons.Default.Send, "Enviar") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDialog(kind: String, close: () -> Unit, save: (List<Entry>) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf("") }
    var times by rememberSaveable { mutableStateOf("1") }
    var showCalendar by remember { mutableStateOf(false) }
    val value = parseMoney(amount)
    val date = parseDate(due)
    val n = if (kind == "bill") times.toIntOrNull() ?: 0 else 1
    val valid = title.isNotBlank() && value != null && n in 1..120 && (kind != "bill" || date != null)
    val titleText = when (kind) { "income" -> "Nova receita"; "bill" -> "Nova conta"; else -> "Nova despesa" }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth(.92f).clip(RoundedCornerShape(28.dp))
            .background(PanelRaised).border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(28.dp))
            .padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(titleText, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Preencha os detalhes abaixo", color = Muted, fontSize = 13.sp)
                }
                IconButton(onClick = close) { Icon(Icons.Default.Close, "Fechar", tint = Muted) }
            }
            Spacer(Modifier.height(18.dp))
            Text("DESCRIÇÃO", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(value = title, onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(), placeholder = { Text("Ex.: Conta de energia") },
                leadingIcon = { Icon(Icons.Default.Edit, null, tint = Muted) },
                singleLine = true, shape = RoundedCornerShape(15.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Red, unfocusedBorderColor = BorderSoft))
            Spacer(Modifier.height(14.dp))
            Text("VALOR POR LANÇAMENTO", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(value = amount, onValueChange = { amount = it },
                modifier = Modifier.fillMaxWidth(), placeholder = { Text("0,00") },
                leadingIcon = { Text("R$", color = Green, fontWeight = FontWeight.Bold) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(15.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Red, unfocusedBorderColor = BorderSoft))
            if (kind == "bill") {
                Spacer(Modifier.height(14.dp))
                Text("VENCIMENTO", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = due, onValueChange = {}, readOnly = true,
                    modifier = Modifier.fillMaxWidth().clickable { showCalendar = true },
                    placeholder = { Text("Escolher data no calendário") },
                    leadingIcon = { Icon(Icons.Default.CalendarMonth, null, tint = Purple) },
                    trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, tint = Muted) },
                    singleLine = true, shape = RoundedCornerShape(15.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Red, unfocusedBorderColor = BorderSoft))
                Spacer(Modifier.height(14.dp))
                Text("QUANTIDADE DE PARCELAS", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = times, onValueChange = { times = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(), placeholder = { Text("1") },
                    leadingIcon = { Icon(Icons.Default.CreditCard, null, tint = Purple) },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(15.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Red, unfocusedBorderColor = BorderSoft))
                if (n > 1 && value != null) {
                    Spacer(Modifier.height(8.dp))
                    Surface(color = Purple.copy(alpha = .12f), shape = RoundedCornerShape(13.dp)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, null, tint = Purple)
                            Spacer(Modifier.width(8.dp))
                            Text("$n parcelas de ${money.format(value)} • Total ${money.format(value * n)}",
                                color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = close, modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, BorderSoft)) {
                    Text("Cancelar", color = Color.White)
                }
                Button(onClick = {
                    save(List(n) { i ->
                        Entry(title = if (n > 1) "${title.trim()} (${i + 1}/$n)" else title.trim(),
                            amount = value!!, type = kind,
                            due = date?.plusMonths(i.toLong())?.format(dateFmt) ?: "",
                            created = System.currentTimeMillis())
                    })
                }, enabled = valid, modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.buttonColors(containerColor = Red)) {
                    Text("Salvar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (showCalendar) {
        val initialMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        val dateState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(onDismissRequest = { showCalendar = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let {
                        due = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().format(dateFmt)
                    }
                    showCalendar = false
                }) { Text("Confirmar", color = Red) }
            },
            dismissButton = { TextButton(onClick = { showCalendar = false }) { Text("Cancelar") } },
            colors = DatePickerDefaults.colors(containerColor = PanelRaised)) {
            DatePicker(state = dateState, showModeToggle = false,
                colors = DatePickerDefaults.colors(containerColor = PanelRaised,
                    titleContentColor = Color.White, headlineContentColor = Color.White,
                    weekdayContentColor = Muted, dayContentColor = Color.White,
                    selectedDayContainerColor = Red, selectedDayContentColor = Color.White,
                    todayContentColor = Red, todayDateBorderColor = Red))
        }
    }
}

