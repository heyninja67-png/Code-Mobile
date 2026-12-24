# Análise do Free Claude Code e adaptação Android

Data da verificação: 23 de dezembro de 2026.

## O que o repositório original realmente oferece

O repositório fornecido, [`Alishahryar1/free-claude-code`](https://github.com/Alishahryar1/free-claude-code), é um proxy/runtime local para conectar diferentes agentes de programação a modelos de vários provedores. Não é um projeto Android pronto para compilar como APK.

O README atual lista:

- 12 harnesses/agentes de programação;
- 4 formatos de API: Anthropic Messages, OpenAI Chat Completions, OpenAI Responses e Gemini;
- 61 provedores, misturando serviços gratuitos, pagos, por assinatura e locais;
- a afirmação de **1,3 bilhão ou mais de tokens gratuitos por mês**;
- uso no celular por Discord e Telegram e sessões Code nativas no navegador.

A marcação de 1,3B+ é uma afirmação de disponibilidade mensal do conjunto de ofertas do projeto, não uma carteira pessoal de 1,3 bilhão de tokens garantidos para cada usuário. O próprio README alerta que disponibilidade e limites de uso gratuito são controlados por cada provedor e podem mudar.

O suporte a celular descrito no README é por Discord/Telegram. As sessões Code no navegador são outra integração e dependem do servidor FCC em execução. Isso não equivale a um APK Android nativo.

## Por que não basta colocar a interface em um WebView

O código atual possui `src/free_claude_code/api/code_sessions_routes.py`, com rotas para bootstrap da interface, listar/criar sessões, consultar detalhes, obter transcript, alterar configurações, enviar/parar tarefas e receber eventos por SSE. A criação de sessão recebe um diretório de trabalho (`cwd`) e a rota consultada seleciona o harness Codex.

As rotas são atendidas por um serviço de sessões mantido pelo servidor em `src/free_claude_code/application/code_sessions/service.py`. O router de Code sessions usa `require_loopback_admin`; o helper `src/free_claude_code/api/admin_security.py` verifica que cliente, Host e Origin estão no contexto local/loopback. Portanto, simplesmente abrir a UI desktop em um WebView do Android não cria o runtime: o servidor, os executáveis/harnesses, o workspace e o contexto de segurança ainda precisariam existir no aparelho.

O `pyproject.toml` fixa `requires-python = "==3.14.10"` e define executáveis CLI como `fcc-server`, `fcc-claude` e `fcc-codex`, além das dependências do servidor. Isso reforça que o repositório original tem uma cadeia de execução de desktop/servidor, não apenas arquivos de interface que possam ser copiados para um APK.

Arquivos importantes do original:

- [`README.md`](https://github.com/Alishahryar1/free-claude-code/blob/main/README.md)
- [`pyproject.toml`](https://github.com/Alishahryar1/free-claude-code/blob/main/pyproject.toml)
- [`LICENSE`](https://github.com/Alishahryar1/free-claude-code/blob/main/LICENSE)
- [`code_sessions_routes.py`](https://github.com/Alishahryar1/free-claude-code/blob/main/src/free_claude_code/api/code_sessions_routes.py)
- [`application/code_sessions/service.py`](https://github.com/Alishahryar1/free-claude-code/blob/main/src/free_claude_code/application/code_sessions/service.py)
- [`admin_security.py`](https://github.com/Alishahryar1/free-claude-code/blob/main/src/free_claude_code/api/admin_security.py)
- [`provider_catalog.py`](https://github.com/Alishahryar1/free-claude-code/blob/main/src/free_claude_code/config/provider_catalog.py)

## Arquitetura escolhida para o APK

Em vez de fingir que o servidor Python e os harnesses desktop foram portados para Android, o Code Mobile é um cliente Android nativo que se conecta diretamente às APIs configuradas pelo usuário.

A primeira versão implementa:

1. Interface Compose inspirada na referência: lista de sessões, mascote pixel-art central, cabeçalho, compositor inferior.
2. Adaptadores para OpenAI Chat Completions e Anthropic Messages.
3. Criptografia local de API keys via Android Keystore.
4. Workspace escolhido pelo seletor de documentos do Android, com ferramentas de listar/ler/pesquisar e aprovação para gravar.
5. Workflow GitHub Actions para gerar APK debug.

Ela **não** replica o roteador completo do FCC, os 61 provedores, os 12 harnesses, as políticas avançadas de fallback/retry, voice notes ou o terminal. Também não promete que o plano gratuito de qualquer serviço continuará disponível.

## Provedores usados nos presets

- **NVIDIA NIM:** endpoint OpenAI-compatível `https://integrate.api.nvidia.com/v1/chat/completions`; o modelo escolhido como preset é `nvidia/nemotron-3.5-super-vl-120b-a12b`.
- **OpenRouter:** endpoint OpenAI-compatível e roteador `openrouter/free`. O OpenRouter documenta limites de requisições para modelos gratuitos; esses limites dependem da conta e da política atual.
- **Groq:** endpoint OpenAI-compatível `https://api.groq.com/openai/v1`; o preset usa `openai/gpt-oss-120b`.

Documentação oficial consultada:

- [NVIDIA NIM — Nemotron 3.5 Super VL API reference](https://build.nvidia.com/nvidia/nemotron-3.5-super-vl-120b-a12b/apireference)
- [OpenRouter — Free models](https://openrouter.ai/collections/free-models)
- [OpenRouter — Rate limits](https://openrouter.ai/docs/api_reference/limits)
- [Groq — OpenAI compatibility](https://console.groq.com/docs/openai)

## Licença e marca

O repositório FCC declara licença AGPL-3.0-only. O Code Mobile deste ZIP é uma implementação independente; nenhum arquivo-fonte do FCC foi copiado para este projeto. O app também usa nome e mascote próprios e informa que não é afiliado à Anthropic. Caso você decida importar código do FCC posteriormente, revise as obrigações da AGPL antes de distribuir o aplicativo combinado.
