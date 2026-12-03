# Geekulator

**Geekulator** é uma calculadora científica, simbólica, matricial, estatística, gráfica, de conversão de unidades e de fórmulas de física e matemática para Android, projetada para operar **100% offline**.

Todo o processamento matemático — incluindo aritmética de precisão arbitrária, parser tolerante a falhas, CAS simbólico determinístico, análise dimensional inline, álgebra linear, cálculo numérico, estatística e amostragem adaptativa de gráficos 2D — é executado em **Rust puro** (`calc-core/`) e exposto para a interface Android em **Kotlin + Jetpack Compose** (`android/`) por meio do **Mozilla UniFFI**, sem código JNI manual e sem lógica matemática duplicada na camada de UI.

---

## Principais Funcionalidades

### 1. Calculadora Científica, Simbólica e Lógica
- **Aritmética de Precisão Arbitrária:** frações racionais exatas e ponto flutuante de alta precisão (`dashu`), com controle configurável de precisão de exibição (`Auto`, `4`, `6`, `8` ou `12` dígitos significativos) e alternância entre formatos padrão, fração exata, notação científica, notação de engenharia (`ENG`) e fatoração em primos.
- **Notação Natural em Linha:** suporte a multiplicação implícita, potências e raízes (`cos²(x)`, `cos^2(x)`), derivadas simbólicas e pontuais (`d/dx(...)`), integrais definidas e indefinidas (`∫(a, b) ... dx`, `∫ ... dx` com `+ C`), somatórios (`∑`), produtórios (`∏`), resolução de equações (`solve(...)`), combinatória e teoria dos números (`nCr`, `nPr`, `gcd`/`mdc`, `lcm`/`mmc`, `mod`, `floor`, `ceil`, `round`, `sign`, `log2`, `log(x; base)`).
- **Lógica, Relações e Validação de Identidades:** operadores relacionais (`==`, `!=`, `<`, `<=`, `>`, `>=`), desigualdades encadeadas (`0 < x <= 10`), conectivos booleanos (`and`, `or`, `xor`, `not`), condicional `if(...)` e verificação simbólica de identidades algébricas, trigonométricas, hiperbólicas, exponenciais e logarítmicas (como `cosh(x) + senh(x) == e^x`).
- **Números Complexos e Unidades Inline:** aritmética complexa em forma retangular e polar (`∠`), além de análise dimensional direta em expressões (ex.: `(120 km/h) to m/s`) com constantes físicas embutidas.
- **Teclado Contextual 5x5 com Núcleo Invariante:** 21 teclas essenciais permanecem permanentemente ancoradas para preservar a memória muscular, enquanto a tecla de modo alterna entre os contextos **Científico**, **Complexos (`Im ∠`)**, **Cálculo (`∫ dx`)**, **Unidades (`SI`)** e **Lógico** (por toque, arraste ou menu flutuante). Inclui popups de variantes estilo Gboard com seleção por arraste, compositores dedicados para integrais, derivadas e séries, catálogo pesquisável (`...`) e preenchimento automático.
- **Qualidade de Vida no Visor e Histórico:** pilha de Desfazer/Refazer (recuperando até um `C` acidental), botões rápidos opcionais de Desfazer/Refazer e Copiar/Colar no visor, colagem por clique longo e gaveta de histórico expansível com fixação no topo, remoção por deslize para a esquerda, inserção rápida do resultado por deslize para a direita e escolha entre reutilizar a expressão ou inserir o resultado.

### 2. Gráficos 2D Interativos
- Plotagem simultânea de múltiplas funções com amostragem adaptativa em Rust, detecção de assíntotas verticais, raízes, extremos locais e interseções.
- Navegação fluida por gestos de pan e pinça (zoom), além de envio direto de antiderivadas e expressões simbólicas para o gráfico (`Plot 2D`).

### 3. Matrizes e Álgebra Linear
- Editor tabular para matrizes com cálculo de determinante (`det`), inversa (`inv`), transposta, traço, posto (`rank`), forma escalonada reduzida (`rref`), autovalores e operações aritméticas em precisão arbitrária.

### 4. Estatística, Regressão e Distribuições
- Tabela X/Y editável com importação rápida de conjuntos de dados (listas 1D ou pares 2D separados por espaço, vírgula, ponto e vírgula ou quebra de linha) e cópia do resumo estatístico formatado.
- Estatísticas descritivas (média, mediana, desvio padrão amostral/populacional, variância, quartis, IQR, mínimo e máximo), regressões (linear, polinomial, exponencial, logarítmica e potência com coeficiente R²) e distribuições de probabilidade.

### 5. Conversor de Unidades
- Conversão bidirecional instantânea e comparação simultânea de todas as unidades em **16 categorias** físicas e digitais (armazenamento SI/IEC, taxa de dados, comprimento, massa, tempo, frequência, área, volume, velocidade, temperatura afim, pressão, energia, potência, força, ângulo e consumo de combustível).
- Pesquisa inteligente de categorias por nome ou unidade e envio direto do valor convertido para o visor principal.

### 6. Biblioteca de Fórmulas de Física e Matemática
- Catálogo pesquisável com dezenas de fórmulas fechadas de Física e Matemática, com **isolamento simbólico interativo de variáveis** (reorganizando automaticamente a equação para qualquer variável alvo), entrada com unidades compatíveis, **favoritos** persistidos e faixa de **fórmulas recentes**.

### 7. Personalização, Idiomas e Backup
- Localização completa em 5 idiomas: **Português (Brasil)**, **Inglês**, **Espanhol**, **Francês** e **Alemão** (com troca instantânea sem recriação brusca da janela).
- Reordenação e ativação/desativação dos modos de teclado e das abas de navegação.
- Opção **Manter tela ligada** (`FLAG_KEEP_SCREEN_ON`) para sessões de estudo ou laboratório.
- **Exportação e importação da sessão em JSON** (variáveis, funções salvas, modo angular e histórico com itens fixados) via Storage Access Framework.

---

## Destaque: Material 3 Expressive

A interface do Geekulator foi construída do zero seguindo os princípios do **Material 3 Expressive** e do **Material You**, priorizando tato, clareza hierárquica e movimento contínuo:

- **Material You e Estúdio de Temas:** suporte nativo a cores dinâmicas extraídas do papel de parede (`dynamicLightColorScheme` / `dynamicDarkColorScheme` no Android 12+), acompanhado de 13 paletas expressivas nomeadas, modos Claro/Escuro/Sistema, modo **AMOLED Pure Black**, 3 níveis de contraste (`Standard`, `Medium`, `High`) e controle de intensidade do matiz tonal nas superfícies.
- **Profundidade Tonal com Matiz do Acento:** hierarquia visual baseada em degraus de superfície (`surfaceContainerLowest` a `surfaceContainerHighest`) suavemente tingidos pela cor primária ativa, com contornos tonais configuráveis e sem sombras artificiais.
- **Geometria Posicional e Morphing ao Toque:** cartões empilhados, listas de histórico e configurações utilizam cantos posicionais agrupados (bordas externas generosas e divisões internas sutis), enquanto as teclas reagem com morphing de polígonos arredondados (`RoundedPolygon`) e escala elástica executada na fase de camada gráfica (`graphicsLayer`).
- **Física de Molas e Transições Expressivas:** uso de `MaterialExpressiveTheme` com `MotionScheme.expressive()`, transições de eixo compartilhado entre catálogo e solucionador de fórmulas, barra de navegação flutuante retrátil com gestos contínuos e tela de carregamento em tela inteira com o **`ContainedLoadingIndicator`** oficial do Material 3 Expressive ao alternar fontes ou idiomas.
- **Tipografia Offline com Algarismos Tabulares (`tnum`):** seletor de fontes 100% offline com instâncias estáticas otimizadas do Google Fonts — **Inter** (padrão), **Rubik** (peso reforçado), **Google Sans** (`opsz = 18`), **Google Sans Text** (`opsz = 17`), **Google Sans Flex** (arredondamento máximo `ROND = 100`) e **Padrão do dispositivo** — todas preservando alinhamento tabular para números.

---

## Arquitetura do Repositório

```text
geekulator/
├── calc-core/
│   └── crates/
│       ├── math-kernel/   # Motor matemático puro em Rust (sem dependências Android/FFI)
│       ├── calc-ffi/      # Fronteira fina com Mozilla UniFFI e cancelamento cooperativo
│       └── calc-cli/      # REPL local em linha de comando para testes rápidos
├── android/
│   └── app/               # Aplicativo Android (Kotlin, Jetpack Compose, Room, DataStore)
├── scripts/
│   ├── build-rust-android.sh          # Compilação cargo-ndk + geração de bindings UniFFI
│   ├── bump-version.sh                # Sincronização centralizada de versão SemVer
│   └── install-release-debug-signed.sh# Build release minificado, assinatura e instalação
├── version.properties     # Fonte única de verdade da versão (Android + Cargo)
├── AGENTS.md              # Diretrizes de arquitetura, qualidade e fluxo de trabalho
├── DESIGN.md              # Especificação visual, cores, tipografia e animações
└── UI_ARCHITECTURE.md     # Arquitetura espacial, teclado contextual e abas
```

### Comandos Principais

```bash
# Testes, lint e formatação do motor Rust
cd calc-core
cargo test --workspace
cargo clippy --workspace --all-targets -- -D warnings
cargo fmt --all -- --check

# Recompilar bibliotecas nativas (.so) e bindings Kotlin via UniFFI
./scripts/build-rust-android.sh

# Compilar, testar e verificar lint do aplicativo Android
cd android
./gradlew assembleDebug testDebugUnitTest lintDebug
```

---

## Aviso sobre Desenvolvimento Assistido por IA

Este aplicativo foi idealizado, direcionado, testado e refinado de forma iterativa pelo seu autor com **auxílio intenso do Antigravity** (agente de desenvolvimento da Google DeepMind), que colaborou extensivamente na implementação do motor matemático em Rust, na ponte UniFFI, na interface em Jetpack Compose, na criação de testes automatizados e na documentação técnica.

---

## Créditos e Inspirações

O Geekulator se apoia e se inspira no trabalho notável de diversos projetos open source, desenvolvedores e iniciativas de design:

### Repositórios e Snippets de Design / UI
- **[XDanfr/Aperture](https://github.com/XDanfr/Aperture)** — Inspiração direta e base conceitual para a hierarquia visual do Material 3 Expressive, o Estúdio de Temas, as paletas expressivas, os swatches tricolores (`ApertureThemeSwatch`) e o padrão de superfícies neutras com matiz do acento (`apertureNeutrals`).
- **[T8RIN/ImageToolbox](https://github.com/T8RIN/ImageToolbox)** — Inspiração direta e base para os padrões de geometria posicional agrupada (`ShapeDefaults.byIndex`), containers tonais de ícones (`IconShapeContainer`), micro-animações orientadas por mola (`expressivePressScale`) e morphing interativo de superfícies.

### Inspirações de Experiência e Ergonomia
- **Google Calculator** — Referência de fluidez tátil e do estilo tipográfico arredondado reproduzido via Google Sans Flex (`ROND = 100`).
- **Gboard** — Referência para o menu flutuante de variantes por toque longo com seleção por arraste contínuo no teclado.
- **Wolfram e GNOME Calculator** — Referência para a notação matemática natural em linha e para a ergonomia de painéis científicos e simbólicos.

### Tipografias (Google Fonts — Offline)
- **Inter** — Desenvolvida por Rasmus Andersson ([rsms/inter](https://github.com/rsms/inter)).
- **Rubik** — Desenvolvida por Philipp Hubert, Sebastian Fischer, Meir Sadan e Cyreal ([googlefonts/rubik](https://github.com/googlefonts/rubik)).
- **Google Sans, Google Sans Text e Google Sans Flex** — Desenvolvidas pelo Google ([google/fonts](https://github.com/google/fonts) e [googlefonts/googlesans-flex](https://github.com/googlefonts/googlesans-flex)).

### Bibliotecas e Ferramentas Fundamentais
- **[Mozilla UniFFI](https://github.com/mozilla/uniffi-rs)** — Geração segura dos bindings entre Rust e Kotlin.
- **[dashu](https://github.com/cmpute/dashu)** — Biblioteca Rust de aritmética inteira, racional e decimal de precisão arbitrária.
- **[AndroidX Jetpack Compose & Material 3 Expressive](https://github.com/androidx/androidx)** — Framework de UI declarativa, `MaterialExpressiveTheme`, `ContainedLoadingIndicator`, `androidx.graphics.shapes`, Room e DataStore.
- **[fontTools](https://github.com/fonttools/fonttools)** — Utilizada para geração das instâncias estáticas e subset Unicode das fontes embutidas offline.
