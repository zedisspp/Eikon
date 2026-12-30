<div align="center">

# Eikon

**Editor de imagem profissional para Android**

Camadas, pincéis, máscaras, efeitos, PSD e exportação em alta qualidade —
numa interface preta, branca e cinza, feita para o toque.

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Versão](https://img.shields.io/badge/vers%C3%A3o-1.0.0-000000?style=flat-square)
![Pacote](https://img.shields.io/badge/pacote-app.eikon.editor-333333?style=flat-square)

</div>

---

## O que é

O **Eikon** é um editor de imagem nativo para Android (Kotlin + Jetpack
Compose), pensado para criar banners, thumbnails e artes completas direto no
celular — com a lógica de um editor profissional de desktop, adaptada para a
tela em pé e para o dedo.

Identidade própria: monograma **E** branco sobre preto AMOLED, temas claro,
escuro e AMOLED em preto, branco e cinzas. Sem cores chamativas, sem
poluição visual.

## Destaques

- **Canvas limpo** — a arte ocupa a tela; painéis flutuantes e menus balão
  aparecem só quando você chama
- **Camadas de verdade** — grupos, máscaras, clipping, blend modes,
  opacidade, efeitos (sombra, brilho, chanfro, contorno, sobreposição),
  travar alfa, mesclar, duplicar e reordenar arrastando
- **PSD import/export** — abre PSD com camadas, grupos, máscaras, efeitos e
  smart objects; exporta PSD editável
- **Pincéis e borracha** — dezenas de presets com prévia do traço, dureza,
  suavidade, estabilizador, simetria e tamanho até 800
- **Texto inteligente** — sempre reeditável, fontes importáveis (TTF/OTF),
  gerenciador de fontes com favoritos
- **Filtros, ajustes e efeitos** — prévia em tempo real, reeditáveis depois
  de aplicados
- **Seleção e remoção de fundo** — seleção por alfa, seleção inteligente do
  assunto e remoção de fundo no aparelho
- **Transformação precisa** — mover, escalar, girar, guias inteligentes de
  encaixe e setas de ajuste fino
- **Projetos com autosave** — galeria com pastas, propriedades, duplicar,
  exportar direto da home e histórico de desfazer de até 200 passos
- **Exportação** — PNG, JPG, WebP, BMP, PSD, ICO e SVG, no tamanho original
  e com DPI do projeto
- **Personalização** — papel de parede da home com ajuste de legibilidade,
  fonte da interface trocável, ocultar barra de status, modo leve para
  celulares fracos
- **Backup completo** — projetos, configurações, fontes, perfil e papel de
  parede num arquivo só
- **Vários idiomas** — segue o idioma do celular por padrão

## Requisitos

- Android 8.0 (API 26) ou superior
- Tela em pé (retrato)

## Build

Requer **JDK 17** e **Android SDK 35**. O projeto usa Gradle 8.14.4 e o
wrapper já vem incluído:

```bash
./gradlew assembleDebug
```

### Release assinado

A assinatura é lida de variáveis de ambiente — nenhuma senha fica no código:

```bash
export EIKON_KEYSTORE_PATH=/caminho/para/sua.keystore
export EIKON_KEYSTORE_PASSWORD=...
export EIKON_KEY_ALIAS=eikon
export EIKON_KEY_PASSWORD=...
./gradlew assembleRelease
```

O APK sai em `app/build/outputs/apk/release/`. **Nunca versione** a keystore
nem as senhas — o `.gitignore` já bloqueia isso.

## Atualizações pelo app

Em **Configurações › Atualizações**, o Eikon consulta a release mais recente
deste repositório, baixa o asset **`Eikon.apk`**, confere pacote e assinatura
e abre o instalador do Android para você confirmar.

Para publicar uma nova versão:

1. Suba `versionCode` e `versionName` em `app/build.gradle.kts`
2. Gere o APK de release assinado (acima) e renomeie para **`Eikon.apk`**
3. No GitHub: **Releases › Draft a new release**, crie a tag `vX.Y.Z`
   (ex.: `v1.0.0`), escreva as novidades e anexe o **`Eikon.apk`**
4. **Publish release** — quem tem o app vê a atualização dentro dele

> O nome do arquivo precisa ser exatamente `Eikon.apk`, senão o app não
> encontra a atualização.

## Estrutura

```
app/src/main/java/app/eikon/editor/
├── MainActivity.kt   interface (home, editor, painéis, configurações)
├── Editor.kt         motor do editor (camadas, pincéis, filtros, export)
├── Psd.kt            importação e exportação PSD
├── PsdExtra.kt       efeitos e smart objects do PSD
├── BgRemove.kt       remoção de fundo e seleção inteligente
├── Packs.kt          packs .eikonpack (paletas, estilos, pincel, tema)
├── Backup.kt         backup e restauração completos
├── Updates.kt        atualização pelo GitHub Releases
├── I18n.kt           traduções da interface
└── SvgIco.kt         exportação SVG e ICO
```

- Pacote: `app.eikon.editor`
- minSdk 26 · targetSdk 35 · compileSdk 35
- Versão atual: **1.0.0** (versionCode 1)

## Créditos e licenças

- Fonte da interface: [Inter](https://rsms.me/inter/) (SIL Open Font
  License 1.1) — ver `INTER-LICENSE.txt`
- Remoção de fundo: ML Kit (Google)
- Ícone, nome e interface originais do projeto
