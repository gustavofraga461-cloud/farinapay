# Farina Pay — aplicativo Android local

Projeto Android nativo em Kotlin + Jetpack Compose, com tema escuro e identidade vermelho/preto. **Não usa Firebase, não exige conta em nuvem e não sincroniza entre aparelhos.** Os lançamentos ficam salvos localmente no próprio celular usando armazenamento privado do aplicativo.

## Build no GitHub Actions
1. Envie o conteúdo deste ZIP para um repositório GitHub.
2. Abra **Actions → Build Farina Pay APK** (ou faça push na branch `main`/`master`).
3. Baixe `farina-pay-debug-apk` em Artifacts.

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
- A área de parcelas ainda é uma visualização inicial; não gera cronograma automático de parcelas nem baixa cada parcela individualmente.
- A Farina IA atual faz cálculos e respostas locais predefinidas; ainda não é um modelo generativo.
- Notificações locais/push e autenticação de membros ainda não estão implementadas.
- Antes de uso real, testar o APK em aparelhos e validar todos os fluxos.
