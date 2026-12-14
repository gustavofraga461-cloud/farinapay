# Farina Pay — aplicativo Android local

Projeto Android nativo em Kotlin + Jetpack Compose, com tema escuro e identidade vermelho/preto. **Não usa Firebase, não exige conta em nuvem e não sincroniza entre aparelhos.** Os lançamentos ficam salvos localmente no próprio celular usando armazenamento privado do aplicativo.

## Build no GitHub Actions
1. Envie o conteúdo deste ZIP para um repositório GitHub.
2. Abra **Actions → Criar APK do Farina Pay** (ou faça push na branch `main`/`master`).
3. Baixe `Farina-Pay-APK` em Artifacts.

## O que esta base inclui
- Painel com saldo calculado a partir das entradas e saídas cadastradas.
- Cadastro local de entradas, despesas e contas.
- Persistência local dos lançamentos mesmo após fechar e abrir o app.
- Resumo e consultas calculadas da Farina IA para saldo, entradas, despesas e contas.
- Interface Android em Kotlin + Jetpack Compose.
- Workflow GitHub Actions para gerar APK debug.
- Logo Farina Pay em SVG e PNG.

## Limitações desta versão
- Os dados existem somente no aparelho em que foram cadastrados. Não há sincronização, backup em nuvem nem compartilhamento familiar automático.
- Parcelas são geradas mês a mês e baixadas uma a uma.
- A Farina IA atual faz cálculos e respostas locais predefinidas; ainda não é um modelo generativo.
- Notificações locais/push e autenticação de membros ainda não estão implementadas.
- Antes de uso real, testar o APK em aparelhos e validar todos os fluxos.


## Atualização 2.1.0

- Corrigido o fluxo de seleção de vencimento: agora há um botão explícito para abrir o calendário.
- Calendário Material 3 com tema escuro e destaques vermelho/roxo do Farina Pay.
- Assistente financeiro local ampliado para consultar saldo, entradas, despesas, contas em aberto, atrasos, vencimentos da semana, parcelas, maiores gastos e localizar recebimentos por valor.
- Reconhece valores escritos como `R$ 5.000,00`, `5mil` e `5k`.
- A análise é feita localmente a partir dos lançamentos armazenados no aparelho; não usa Firebase, servidor ou sincronização.
