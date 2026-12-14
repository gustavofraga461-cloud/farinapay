package com.farinapay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

private val Bg = Color(0xFF090A0D)
private val Surface = Color(0xFF17191F)
private val Red = Color(0xFFFF3045)
private val Green = Color(0xFF31D18B)
private val Muted = Color(0xFF9BA1AE)
private val money = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))

data class Entry(val id: String = UUID.randomUUID().toString(), val title: String = "", val amount: Double = 0.0, val type: String = "expense", val due: String = "", val paid: Boolean = false, val createdBy: String = "Membro")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FarinaPay() }
    }
}

@Composable
fun FarinaPay() {
    var familyCode by remember { mutableStateOf("familia-demo") }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("Início") }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("farina_pay_local", Context.MODE_PRIVATE) }
    val gson = remember { Gson() }
    var entries by remember {
        mutableStateOf(try {
            val raw = prefs.getString("entries", "[]") ?: "[]"
            val type = object : TypeToken<List<Entry>>() {}.type
            gson.fromJson<List<Entry>>(raw, type) ?: emptyList()
        } catch (_: Exception) { emptyList() })
    }
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("Olá! Sou a Farina IA. Pergunte sobre saldo, despesas, contas ou parcelas.") }
    var showAdd by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf("expense") }

    LaunchedEffect(entries) {
        prefs.edit().putString("entries", gson.toJson(entries)).apply()
    }

    val income = entries.filter { it.type == "income" }.sumOf { it.amount }
    val expenses = entries.filter { it.type != "income" }.sumOf { it.amount }
    val balance = income - expenses
    MaterialTheme(colorScheme = darkColorScheme(primary = Red, background = Bg, surface = Surface)) {
        Scaffold(containerColor = Bg, bottomBar = {
            NavigationBar(containerColor = Surface) {
                listOf("Início", "Contas", "Parcelas", "Farina IA").forEach { item ->
                    NavigationBarItem(selected = tab == item, onClick = { tab = item },
                        icon = { Icon(when(item) { "Início" -> Icons.Default.Home; "Contas" -> Icons.Default.ReceiptLong; "Parcelas" -> Icons.Default.CreditCard; else -> Icons.Default.AutoAwesome }, null) },
                        label = { Text(item, fontSize = 10.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Red, selectedTextColor = Red, indicatorColor = Bg))
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("F", color = Red, fontSize = 32.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(8.dp))
                    Column { Text("Farina Pay", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("FINANÇAS DA FAMÍLIA", color = Muted, fontSize = 9.sp, letterSpacing = 2.sp) }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.NotificationsNone, null, tint = Color.White)
                }
                when (tab) {
                    "Início" -> {
                        Text("Olá! 👋", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("Resumo financeiro da família", color = Muted)
                        Spacer(Modifier.height(16.dp))
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF25151B)), shape = RoundedCornerShape(22.dp)) {
                            Column(Modifier.padding(20.dp)) {
                                Text("SALDO ATUAL", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                                Text(money.format(balance), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(14.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column { Text("Entradas", color = Muted, fontSize = 12.sp); Text(money.format(income), color = Green, fontWeight = FontWeight.Bold) }
                                    Column { Text("Saídas", color = Muted, fontSize = 12.sp); Text(money.format(expenses), color = Red, fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ActionTile("＋ Entrada", Green) { kind = "income"; showAdd = true }
                            ActionTile("－ Despesa", Red) { kind = "expense"; showAdd = true }
                            ActionTile("＋ Conta", Color(0xFF6D75FF)) { kind = "bill"; showAdd = true }
                        }
                        Spacer(Modifier.height(20.dp))
                        Text("Movimentações recentes", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        EntryList(entries.takeLast(8).reversed())
                    }
                    "Contas" -> { Text("Contas a pagar", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(12.dp)); EntryList(entries.filter { it.type == "bill" || it.type == "expense" }.reversed()) }
                    "Parcelas" -> { Text("Parcelamentos", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(8.dp)); Text("Registre uma compra parcelada como conta e acompanhe cada parcela no grupo familiar.", color = Muted); EntryList(entries.filter { it.title.contains("parcela", true) }.reversed()) }
                    else -> {
                        Text("Farina IA ✦", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text("Assistente financeiro da família", color = Muted)
                        Spacer(Modifier.height(14.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = Surface)) { Text(answer, Modifier.padding(16.dp), color = Color.White) }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(question, { question = it }, Modifier.fillMaxWidth(), placeholder = { Text("Ex.: quanto gastamos este mês?") }, colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                        Button(onClick = {
                            val q = question.lowercase()
                            answer = when {
                                "saldo" in q -> "O saldo registrado é ${money.format(balance)}."
                                "entrada" in q || "receb" in q -> "As entradas registradas somam ${money.format(income)}."
                                "gasto" in q || "despesa" in q -> "As saídas registradas somam ${money.format(expenses)}."
                                "conta" in q -> "Há ${entries.count { it.type == "bill" && !it.paid }} contas pendentes registradas."
                                "parcela" in q -> "Há ${entries.count { it.title.contains("parcela", true) }} lançamentos identificados como parcelas."
                                else -> "Posso calcular saldo, entradas, despesas e quantidade de contas com os dados disponíveis. Para respostas inteligentes completas, configure a função segura de IA descrita no README."
                            }
                            question = ""
                        }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Perguntar") }
                    }
                }
            }
        }
    }
    if (showAdd) {
        AlertDialog(onDismissRequest = { showAdd = false }, containerColor = Surface,
            title = { Text(when(kind) { "income" -> "Nova entrada"; "bill" -> "Nova conta"; else -> "Nova despesa" }, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Nome") })
                    OutlinedTextField(amount, { amount = it }, label = { Text("Valor (ex.: 120,50)") })
                    OutlinedTextField(due, { due = it }, label = { Text("Vencimento (opcional)") })
                }
            },
            confirmButton = { TextButton(onClick = {
                val value = amount.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                if (title.isNotBlank() && value > 0) {
                    val entry = Entry(title = title, amount = value, type = kind, due = due)
                    entries = entries + entry
                }
                title = ""; amount = ""; due = ""; showAdd = false
            }) { Text("Salvar", color = Red) } },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancelar", color = Muted) } })
    }
}

@Composable
fun androidx.compose.foundation.layout.RowScope.ActionTile(label: String, color: Color, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.weight(1f).height(76.dp), colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(16.dp)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(label, color = color, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun EntryList(items: List<Entry>) {
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items) { e ->
            Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(if (e.due.isBlank()) e.type else "${e.type} • ${e.due}", color = Muted, fontSize = 11.sp)
                    }
                    Text((if (e.type == "income") "+" else "−") + money.format(e.amount), color = if (e.type == "income") Green else Red, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
