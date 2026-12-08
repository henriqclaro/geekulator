<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/readme/banner-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="docs/readme/banner-light.svg" />
    <img src="docs/readme/banner-dark.svg" width="880" alt="Geekulator: Calculadora Científica, Simbólica, Matricial e Gráfica Offline para Android" />
  </picture>
</p>

<div align="center">

[English](README.md) &nbsp;|&nbsp; **Português (Brasil)**

<br />

[![Android API 26+](https://img.shields.io/badge/Android-API%2026+-3DDC84?style=for-the-badge&logo=android&logoColor=0B1C12)](https://developer.android.com/tools/releases/platforms#8.0)
[![Rust](https://img.shields.io/badge/Rust-Motor%20Matemático-DEA584?style=for-the-badge&logo=rust&logoColor=1B130E)](calc-core/crates/math-kernel)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=FFFFFF)](https://developer.android.com/compose)
[![Material 3 Expressive](https://img.shields.io/badge/Material%203-Expressive-1967D2?style=for-the-badge&logo=materialdesign&logoColor=FFFFFF)](#material-3-expressive)
[![UniFFI](https://img.shields.io/badge/Ponte-Mozilla%20UniFFI-3B5BDB?style=for-the-badge)](https://mozilla.github.io/uniffi-rs/)
[![Offline](https://img.shields.io/badge/Modo-100%25%20Offline-006A66?style=for-the-badge)](#arquitetura)
[![Versão](https://img.shields.io/badge/Versão-1.9.0-4F378B?style=for-the-badge)](https://github.com/henriqclaro/geekulator/releases/latest)

</div>

<p align="center">
  <a href="#visão-geral">Visão Geral</a> &middot;
  <a href="#espaços-de-trabalho">Abas</a> &middot;
  <a href="#funcionalidades">Funcionalidades</a> &middot;
  <a href="#material-3-expressive">Material 3 Expressive</a> &middot;
  <a href="#arquitetura">Arquitetura</a> &middot;
  <a href="#compilação">Compilação</a> &middot;
  <a href="#créditos-e-inspirações">Créditos</a>
</p>

---

<a id="visão-geral"></a>
## Visão Geral

**Geekulator** é uma calculadora científica, simbólica, matricial, estatística, gráfica, de conversão de unidades e de fórmulas de física e matemática para Android, projetada para operar **100% offline**.

Todo o processamento matemático — aritmética de precisão arbitrária, parser tolerante a falhas, CAS simbólico determinístico, análise dimensional em linha, álgebra linear, cálculo numérico, estatística e amostragem adaptativa de gráficos 2D — é executado em um **núcleo 100% em Rust puro** (`calc-core/`). A interface Android (`android/`) é construída em **Kotlin + Jetpack Compose** e comunica-se com o Rust via **Mozilla UniFFI**, sem código JNI manual e sem lógica matemática duplicada em Kotlin.

> [!NOTE]
> **Aviso sobre Desenvolvimento Assistido por IA:** Este aplicativo foi idealizado, direcionado, testado e refinado de forma iterativa pelo seu autor com **auxílio intenso do Antigravity** (agente de desenvolvimento da Google DeepMind), que colaborou extensivamente no motor matemático em Rust, na ponte UniFFI, na interface em Jetpack Compose, nos testes automatizados e na documentação técnica.

---

<a id="espaços-de-trabalho"></a>
## Seis Espaços de Trabalho Integrados

O Geekulator organiza suas ferramentas em seis abas dedicadas, acessíveis por uma barra flutuante inferior retrátil e orientada por gestos:

| Aba | Principais Recursos |
| :--- | :--- |
| **Expressões** | Avaliação científica, complexa, simbólica (CAS), cálculo, unidades inline e validação lógica/identidades em precisão arbitrária, com teclado contextual `5×5` e histórico interativo. |
| **Gráficos 2D** | Plotagem adaptativa de múltiplas funções e **pontos `(x; y)`** estilo Desmos com pan/pinch e zoom por duplo toque, rótulos numéricos e em múltiplos de `π`, modo **Trace** por toque longo com snap magnético, visibilidade/cor/estilo por curva, **overlay tracejado da derivada `f'(x)`**, **exportação/compartilhamento em PNG**, painel de **Intervalo e Predefinições**, detecção de assíntotas/raízes/extremos/interseções e envio direto (`Plot 2D`) de resultados simbólicos e regressões. |
| **Matrizes** | Editor tabular (`A`, `B`, `C`) com atalhos rápidos (`I`, `0`, `A ↔ B`, reaproveitar resultado), determinante (`det`), inversa (`inv`), transposta, traço, posto (`rank`), forma escalonada reduzida (`rref`), resolução `Ax = b`, autovalores e aritmética matricial em precisão arbitrária. |
| **Estatística** | Tabela X/Y editável com importação rápida 1D/2D por colagem, cópia do resumo formatado, estatísticas descritivas, regressões (linear, polinomial, exponencial, logarítmica e potência com R² e botão **Plotar em Gráficos 2D**) e distribuições de probabilidade. |
| **Conversor** | Conversão bidirecional 1-para-1, faixa rápida de **pares favoritos** persistidos e comparação simultânea de todas as unidades em **16 categorias** físicas e digitais (armazenamento SI/IEC, taxas de dados, temperatura afim, consumo recíproco, etc.) com busca por unidade. |
| **Fórmulas** | Biblioteca pesquisável de Física e Matemática com **renderização matemática 2D nativa** (frações, radicais, potências, subscritos), **isolamento simbólico interativo**, modo **Padrão** para equações canônicas, cópia em ASCII/LaTeX, busca por tags contextuais nos 5 idiomas, **favoritos** e faixa de **recentes**. |

---

<a id="funcionalidades"></a>
## Funcionalidades Principais

### Motor Científico, Simbólico e Lógico
- **Aritmética de Precisão Arbitrária:** frações racionais exatas e decimais de alta precisão via `dashu`, com controle fino de precisão (`Auto` ou `1`–`12` dígitos com stepper acelerado ao segurar), input e resultados em linha única com rolagem horizontal (até 14 casas no preview e 12 no resultado final, com indicadores `"…"` animados nas extremidades) e divulgação progressiva (**Padrão**, **Fração Exata**, **Arredondar/Teto/Piso**, **Científica**, **Engenharia**, **Fatores Primos** e **Forma Polar**).
- **Notação Matemática Natural em Linha:** multiplicação implícita, potências com sobrescrito ou circunflexo (`cos²(x)`, `cos^2(x)`), derivadas simbólicas e pontuais (`d/dx(...)`), integrais definidas e indefinidas (`∫(a, b) ... dx`, `∫ ... dx` com `+ C`), somatórios (`∑`), produtórios (`∏`), resolução de equações (`solve(...)`), combinatória e teoria dos números (`nCr`, `nPr`, `gcd`/`mdc`, `lcm`/`mmc`, `mod`, `floor`, `ceil`, `round`, `sign`, `log2`, `log(x; base)`).
- **Lógica, Relações e Validação de Identidades:** operadores relacionais (`==`, `!=`, `<`, `<=`, `>`, `>=`), desigualdades encadeadas (`0 < x <= 10`), conectivos booleanos (`and`, `or`, `xor`, `not`), condicional `if(...)` e verificação simbólica de identidades algébricas, trigonométricas, hiperbólicas, exponenciais e logarítmicas (como `cosh(x) + senh(x) == e^x`).
- **Segurança de Recursos e Cancelamento Cooperativo:** toda avaliação roda fora da thread principal com limites rígidos de profundidade/bits/passos e cancelamento cooperativo instantâneo (`CancellationToken`) a cada nova tecla digitada.

### Teclado Contextual `5×5` e Qualidade de Vida
- **Núcleo Invariante `5×5`:** 21 teclas fundamentais (`0`–`9`, `.`, `%`, `+`, `−`, `×`, `÷`, `(`, `)`, `C`, `⌫`, `=`) permanecem sempre fixas em todos os modos para preservar a memória muscular.
- **Modos Contextuais Sincronizados:** alterne por toque, arraste ou menu longo na tecla de modo para atualizar em sincronia as teclas contextuais e a faixa superior de atalhos:

| Modo | Teclas Contextuais na Grade | Faixa Superior de Atalhos |
| :--- | :--- | :--- |
| **`Sci` (Científico)** | `^` (`√`), `π` (`e`), `x` (`y`) | `sin`, `cos`, `tan`, `ln`, `log`, `√` |
| **`Im ∠` (Complexos)** | `^` (`π`), `∠` (`°`), `i` (`\|z\|`) | `re`, `im`, `conj`, `arg`, `\|z\|`, `polar` |
| **`∫ dx` (Cálculo)** | `^` (`√`), `;` (`=`), `x` (`y`) | `d/dx`, `∫`, `∑`, `∏`, `solve`, `expand` |
| **`SI` (Unidades)** | `^` (`e`), `to` (`π`), `Ans` (`x`) | `km`, `m/s`, `N`, `J`, `W`, `c` |
| **`Log` (Lógico)** | `==` (`≠`), `and` (`or`), `x` (`y`), `if` (`not`) | `and`, `or`, `xor`, `not`, `if`, `==` |

- **Paridade de Entrada em Três Vias:** toque simples nos glifos principais, deslize para cima nos atalhos secundários ou toque longo para popups estilo Gboard com seleção por arraste; compositores visuais dedicados para integrais, derivadas e séries; catálogo pesquisável (`...`) com exemplos executáveis.
- **Visor e Histórico Interativo:** parênteses fantasma com fechamento automático, pilha de Desfazer/Refazer (recuperando até um `C` acidental), botões simbólicos opcionais de Desfazer/Refazer e Copiar/Colar, botão rápido **Enviar resultado para o input (`↑`)**, criação e edição direta de variáveis/funções no drawer `fx`, busca rápida na gaveta de histórico (com fixação no topo, deslize para remover/inserir) e **seletor completo de 24 prefixos SI** no catálogo de unidades.

<details>
<summary><strong>Exemplos de Sintaxe Natural em Linha</strong></summary>

```text
# Cálculo e CAS Simbólico
d/dx(x^3 * sin(x))
d/dx(x^3 * sin(x)) | x = 2
∫(0, π) sin(x) dx
∫ x^2 * e^x dx
∑(k = 1, 10) k^2
solve(x^2 - 2 = 0, x)

# Identidades e Lógica
cosh(x) + senh(x) == e^x
sin²(x) + cos²(x) == 1
0 < 50 cm <= 1 m
if(x > 0; sqrt(x); 0)

# Unidades, Complexos e Teoria dos Números
(120 km/h) to m/s
(3 + 4i) * (2 ∠ 30°)
mmc(12; 18) + mdc(48; 18)
nCr(10; 3)
```

</details>

### Personalização, Idiomas e Portabilidade
- **5 Idiomas:** Português (Brasil), Inglês, Espanhol, Francês e Alemão — com troca instantânea sem recriação brusca da janela.
- **Backup da Sessão (JSON):** exportação e importação local de variáveis, funções salvas, modo angular, histórico com itens fixados e, opcionalmente, **preferências de aparência e layout** via Storage Access Framework.
- **Fontes Personalizadas e Espaço Configurável:** importe arquivos de fonte `.ttf`, `.otf`, `.ttc` ou `.otc` (com fallback do Android), reordene ou ative/desative modos do teclado e abas de navegação, ative **Manter tela ligada** e ajuste separador decimal, sinal de multiplicação (`×` vs `*`) e comportamento da porcentagem (`Relativa` vs `Literal`).
- **Atualizador via GitHub, Splash Screen e Ícone Adaptativo:** Splash Screen nativa Android 12+ e ícone adaptativo minimalista `2×2` com tema monocromático **Material You**, além de aviso automático de nova versão na abertura com destaques do changelog (opções *Mais tarde* e *Pular esta versão*) e cache verificado do APK nas Configurações.

---

<a id="material-3-expressive"></a>
## Destaque: Material 3 Expressive

O Geekulator foi desenhado sobre os tokens do **Material 3 Expressive** e do **Material You**, usando movimento, forma e tipografia a serviço da clareza tátil e matemática:

| Pilar | Implementação no Geekulator |
| :--- | :--- |
| **Material You e Estúdio de Temas** | Cores dinâmicas nativas do papel de parede (`dynamicLightColorScheme` / `dynamicDarkColorScheme` no Android 12+), 13 paletas expressivas e gerador de **Cor Semente Personalizada** (sliders de Matiz e Saturação), **Personalidade da Paleta** (`Tonal`, `Vibrante`, `Expressiva`, `Mono`), modo Claro/Escuro/Sistema, **AMOLED Pure Black**, 3 níveis de contraste (`Standard`, `Medium`, `High`) e slider háptico de intensidade tonal. |
| **Pré-visualização ao Vivo Interativa** | Cartão interativo no topo de Aparência com equação 2D real (`E = m·c²`) e 4 teclas clicáveis que reagem instantaneamente à paleta, personalidade, cor personalizada, **Esquema de Cores das Teclas** (`Minimal`, `Equilibrado`, `Colorido`), arredondamento, contornos, efeito magnético, bounce, hápticos e tipografia. |
| **Geometria Posicional e Morphing** | Cartões agrupados de configurações, histórico, conversor e fórmulas usam cantos posicionais (`20–24dp` externos, `6dp` internos); teclas fazem morphing com `RoundedPolygon`, `MaterialShapes.Sunny` destaca fórmulas favoritas e o **Efeito Magnético** opcional pulsa sutilmente as teclas vizinhas ao pressionar. |
| **Física de Molas, Transições e Hápticos** | `MaterialExpressiveTheme` com `MotionScheme.expressive()`, **Container Transform** (`SharedTransitionLayout`) ao abrir fórmulas, transformação contínua em elemento único do preview para o resultado final ao apertar `=`, perfis de **Estilo Háptico** (`Suave`, `Nítido`, `Tátil`) e overlay em tela inteira com **`ContainedLoadingIndicator`** ao trocar fonte ou idioma. |
| **Tipografia Offline e Fonte LaTeX** | Fontes 100% offline com algarismos tabulares (`tnum`) — **Inter** (padrão), **Rubik** (pesos reforçados 500–800), **Google Sans** (`opsz = 18`), **Google Sans Text** (`opsz = 17`), **Google Sans Flex** (`ROND = 100`), **Computer Modern / LaTeX** (**New Computer Modern Book** com itálico matemático autêntico, disponível para todo o app ou por toggle exclusivo para fórmulas 2D) e **Padrão do dispositivo**. |

---

<a id="arquitetura"></a>
## Arquitetura

```mermaid
flowchart LR
    UI["Interface Jetpack Compose<br/>Material 3 Expressive"] -->|Eventos Discretos| VM["CalculatorViewModel<br/>UDF + StateFlow"]
    VM -->|Dispatchers.Default + CancelToken| FFI["calc-ffi<br/>Ponte Mozilla UniFFI"]
    FFI -->|RwLock Thread-Safe| KERNEL["math-kernel (Rust Puro)<br/>Parser, CAS, Unidades, Gráficos, Matrizes, Estatística"]
    VM <-->|Persistência| DB["Room DB + DataStore<br/>Histórico, Sessão e Preferências"]
```

<details>
<summary><strong>Estrutura do Repositório</strong></summary>

```text
geekulator/
├── calc-core/
│   └── crates/
│       ├── math-kernel/   # Motor matemático puro em Rust (sem dependências Android/FFI)
│       ├── calc-ffi/      # Fronteira fina com Mozilla UniFFI e cancelamento cooperativo
│       └── calc-cli/      # REPL local em linha de comando para testes rápidos
├── android/
│   └── app/               # Kotlin + Jetpack Compose + Material 3 Expressive + Room + DataStore
├── docs/
│   └── readme/            # Banners vetoriais SVG adaptativos (claro/escuro)
├── scripts/
│   ├── build-rust-android.sh           # Compilação cargo-ndk + geração de bindings UniFFI
│   ├── bump-version.sh                 # Sincronização centralizada de versão SemVer (Android + Cargo + READMEs)
│   ├── sync-readme-version.sh          # Sincroniza/valida badges de versão nos READMEs
│   ├── build-release-apk.sh            # Gera APK oficial assinado + checksum SHA-256
│   ├── publish-github-release.sh       # Publicador semi-automático no GitHub (rascunho por padrão)
│   └── install-release-debug-signed.sh # Build release minificado, assinatura e instalação
├── version.properties     # Fonte única de verdade da versão (Android + Cargo)
├── AGENTS.md              # Diretrizes de arquitetura, qualidade e fluxo de trabalho
├── DESIGN.md              # Especificação visual, cores, tipografia e animações
└── UI_ARCHITECTURE.md     # Arquitetura espacial, teclado contextual e abas
```

</details>

---

<a id="compilação"></a>
## Compilação e Verificação

<details>
<summary><strong>Pré-requisitos e Comandos (Rust, UniFFI, Android)</strong></summary>

### 1. Verificação do Motor Rust e FFI
```bash
cd calc-core
cargo test --workspace
cargo clippy --workspace --all-targets -- -D warnings
cargo fmt --all -- --check
```

### 2. Compilação Cruzada das Bibliotecas Nativas e Bindings UniFFI
Requer `cargo-ndk` e os targets Android do Rust (`aarch64-linux-android`, `x86_64-linux-android`):
```bash
./scripts/build-rust-android.sh
```

### 3. Compilação, Testes Unitários e Lint do Android
```bash
cd android
./gradlew assembleDebug testDebugUnitTest lintDebug
```

### 4. REPL Local em Linha de Comando (Sem Emulador)
```bash
cd calc-core
cargo run -p calc-cli
```

</details>

---

<a id="créditos-e-inspirações"></a>
## Créditos e Inspirações

O Geekulator apoia-se e inspira-se no trabalho de diversos projetos open source, desenvolvedores, designers de tipografia e bibliotecas:

| Projeto / Autor | Papel e Inspiração |
| :--- | :--- |
| **[XDanfr/Aperture](https://github.com/XDanfr/Aperture)** | Hierarquia visual, Estúdio de Temas Material 3 Expressive, paletas expressivas, swatches tricolores (`ApertureThemeSwatch`) e superfícies neutras com matiz do acento (`apertureNeutrals`). |
| **[T8RIN/ImageToolbox](https://github.com/T8RIN/ImageToolbox)** | Geometria posicional agrupada (`ShapeDefaults.byIndex`), badges tonais de ícones (`IconShapeContainer`), micro-animações orientadas por mola (`expressivePressScale`) e morphing interativo ao toque. |
| **Google Calculator, Gboard, Wolfram e GNOME Calculator** | Inspirações de ergonomia e UX: tipografia numérica arredondada, popups de variantes por toque longo com seleção por arraste, notação matemática natural em linha e painéis científicos. |
| **Rasmus Andersson — [Inter](https://github.com/rsms/inter)** | Tipografia padrão offline da interface e numerais tabulares. |
| **Hubert & Fischer, Meir Sadan, Cyreal — [Rubik](https://github.com/googlefonts/rubik)** | Opção tipográfica geométrica arredondada offline. |
| **Google — [Google Sans, Text e Flex](https://github.com/google/fonts)** | Opções offline Google Sans (`opsz=18`), Google Sans Text (`opsz=17`) e Google Sans Flex (`ROND=100`) ([googlesans-flex](https://github.com/googlefonts/googlesans-flex)). |
| **[Mozilla UniFFI](https://github.com/mozilla/uniffi-rs)** | Geração segura e ergonômica dos bindings entre Rust e Kotlin. |
| **[dashu](https://github.com/cmpute/dashu)** | Biblioteca Rust de aritmética inteira, racional e decimal de precisão arbitrária. |
| **[AndroidX Jetpack Compose e Material 3 Expressive](https://github.com/androidx/androidx)** | Framework de UI declarativa, `MaterialExpressiveTheme`, `ContainedLoadingIndicator`, `androidx.graphics.shapes`, Room e DataStore. |
| **[fontTools](https://github.com/fonttools/fonttools)** | Instanciação estática e subset Unicode das fontes embutidas offline. |
