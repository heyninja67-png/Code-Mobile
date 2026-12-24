# Code Mobile

Cliente Android independente para sessões de programação com IA, inspirado na composição visual minimalista da imagem de referência enviada. **Não é o Claude Code**, não é um produto da Anthropic e não se apresenta como software oficial da Anthropic.

## O que já está no projeto

- Interface Android nativa com Jetpack Compose, pensada primeiro para celulares em modo retrato.
- Tela de sessões, tela **New session**, conversa e compositor de prompt preso à parte inferior.
- Mascote pixel-art original em PNG e paleta clara com detalhes coral.
- Configuração de API key para NVIDIA NIM, OpenRouter, Groq, Anthropic Messages e endpoints OpenAI-compatíveis personalizados.
- Respostas em streaming por Server-Sent Events para OpenAI Chat Completions e Anthropic Messages.
- Histórico de sessões salvo localmente.
- Chaves de API criptografadas com AES-GCM usando Android Keystore. As chaves não ficam no código-fonte, no APK de CI ou no GitHub Actions.
- Modo Workspace usando o seletor de pastas do Android. A IA pode listar, ler e pesquisar arquivos de texto. **Toda gravação de arquivo exige sua aprovação explícita em uma janela de confirmação.**
- Workflow do GitHub Actions para compilar um APK debug e publicar o APK como artefato.

## Limite importante desta primeira versão

Este projeto é um **cliente Android de APIs com ferramentas de workspace limitadas**. Ele não é uma portabilidade completa do servidor Free Claude Code (FCC) e não inclui um harness de terminal como Codex ou Claude Code. Não executa comandos de shell, não compila o projeto selecionado no próprio celular, não instala agentes CLI e não reproduz o roteamento/fallback completo dos 61 provedores do FCC.

As ferramentas de workspace funcionam somente dentro da pasta que você escolheu pelo seletor de documentos do Android. Os caminhos são relativos a essa pasta. O app bloqueia diretórios gerados/dependências comuns (`.git`, `node_modules`, `.gradle`, `build`, `dist`), nomes comuns de arquivos secretos e certificados/chaves. Arquivos binários não são manipulados pelas ferramentas de texto. Não existe ferramenta de terminal arbitrário.

O modo Workspace depende de o modelo/provedor aceitar chamadas de ferramentas no formato OpenAI Chat Completions. Alguns modelos gratuitos não oferecem essa capacidade. Se um endpoint rejeitar a propriedade `tools`, desative **Workspace tools** em Settings e use o modo de conversa.

## Configurar provedores e API keys

Abra **Settings** pelo ícone no topo, selecione o provedor, confira o endpoint e o ID do modelo, cole sua própria API key e pressione **Save settings**. A chave é criptografada e armazenada no dispositivo. Ela só é enviada ao endpoint que você configurou quando uma chamada é feita.

| Provedor | Base URL | Modelo sugerido |
| --- | --- | --- |
| NVIDIA NIM | `https://integrate.api.nvidia.com/v1` | `nvidia/nemotron-3.5-super-vl-120b-a12b` |
| OpenRouter | `https://openrouter.ai/api/v1` | `openrouter/free` |
| Groq | `https://api.groq.com/openai/v1` | `openai/gpt-oss-120b` |
| Anthropic Messages | `https://api.anthropic.com` | Informe um ID de modelo atualmente liberado na sua conta Anthropic |
| Personalizado | URL HTTPS do seu provedor, normalmente terminando em `/v1` | Informe o ID exato do modelo no provedor |

**Modelo gratuito não significa API anônima.** A maioria dos serviços hospedados exige conta e API key. Cotas, modelos disponíveis, limites diários e regras de uso são definidos pelos provedores e podem mudar. O roteador `openrouter/free` tenta selecionar um modelo gratuito elegível, mas continua sujeito aos limites do OpenRouter e do provedor selecionado.

O preset NVIDIA usa a API NIM e o ID do modelo Nemotron 3.5 Super VL. Acesso a modelos de teste/uso gratuito depende da conta e das condições da NVIDIA; o projeto não contém credenciais compartilhadas.

### Formatos de API

- NVIDIA NIM, OpenRouter, Groq e Personalizado usam o formato OpenAI Chat Completions.
- Anthropic usa Messages API (`/v1/messages`) e o cabeçalho `anthropic-version`.
- Para provedores personalizados, informe a raiz HTTPS da API. O app acrescenta `/chat/completions` ou `/v1/messages`, conforme o formato.
- O botão **Test connection** consulta a lista de modelos do endpoint. Alguns gateways personalizados não implementam essa rota; nesse caso, informe manualmente o ID exato do modelo.

## Gerar o APK pelo GitHub Actions

1. Crie um repositório novo no GitHub e envie o conteúdo deste ZIP para a raiz dele.
2. Confirme que `.github/workflows/android-build.yml` foi enviado.
3. Abra **Actions → Android APK → Run workflow**. Um push para `main` ou `mobile-preview` também inicia a compilação.
4. Abra a execução concluída e baixe o artefato `CodeMobile-debug-apk`.
5. Extraia `CodeMobile-debug.apk` e instale-o no Android.

O projeto usa `minSdk 26`. Ele não inclui bibliotecas nativas específicas de CPU; o APK Java/Android gerado pode ser instalado em aparelhos ARM64 compatíveis.

O workflow gera um **APK debug**, não um pacote release assinado para publicação na Play Store. Não é necessário configurar segredo de API no GitHub Actions: as credenciais são digitadas dentro do app instalado.

## Compilação local

Requisitos: JDK 17, Android SDK Platform 35, Build Tools 35.0.0 e Gradle 8.10.2.

```bash
gradle --no-daemon :app:assembleDebug
```

Saída:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Estrutura do projeto

```text
app/src/main/java/com/ninja/code/
  MainActivity.kt                  Entrada visual e telas Compose
  data/
    ApiClient.kt                   Adaptadores HTTP e streaming SSE
    ApiMessageMapper.kt             Conversão do histórico para mensagens API
    CodeViewModel.kt                Sessões, configurações e ciclo do agente
    LocalStore.kt                   Persistência local
    Models.kt                       Modelos e estado da interface
    ProviderCatalog.kt               Presets dos provedores
    SecureKeyVault.kt                Criptografia das API keys via Android Keystore
    ToolDefinitions.kt               Esquemas de chamadas de ferramentas
  workspace/
    WorkspaceRepository.kt           Acesso SAF, leitura e gravação controlada
app/src/main/res/drawable/
  pixel_mascot.png                   Arte original do mascote
.github/workflows/
  android-build.yml                  Workflow para gerar o APK
```

## Segurança e privacidade

- Nunca coloque uma API key em issues, README, arquivos de código, commits ou logs do Actions.
- O app não tem backend intermediário: as chamadas vão diretamente do aparelho ao endpoint configurado.
- As chaves são criptografadas com AES-GCM; a chave AES fica no Android Keystore.
- A IA não pode gravar um arquivo sem você aprovar a mudança dentro do app.
- Não há execução de comandos, terminal arbitrário ou envio automático da pasta inteira para um servidor.
- Confira preços, retenção de dados e política de privacidade do provedor antes de enviar código proprietário.

## Licença

O código original deste projeto está sob MIT. Esta é uma implementação independente e não inclui arquivos de código copiados do Free Claude Code. As notas de análise do projeto original estão em [`docs/REVERSE_ENGINEERING.md`](docs/REVERSE_ENGINEERING.md).
