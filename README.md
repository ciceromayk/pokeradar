# PokeRadar Fake GPS

App Android nativo (Kotlin) que permite definir uma localização fictícia no
mapa e transmiti-la ao sistema através do provedor de localização de teste do
Android, com um joystick opcional para simular movimento contínuo.

## Como funciona

O Android permite que **um único app por vez** seja designado, manualmente
pelo usuário, como "app de localização fictícia" em **Opções do
desenvolvedor**. Não existe forma de ativar isso programaticamente — é uma
proteção do próprio sistema. Uma vez selecionado, o app pode usar
`LocationManager.addTestProvider` / `setTestProviderLocation` para publicar
coordenadas falsas que substituem o GPS/rede reais para todos os apps do
aparelho.

Este projeto não usa root, nem hooks, nem tenta contornar essa exigência —
ele apenas implementa a API oficial de teste de localização do Android.

## Stack

- Kotlin, ViewBinding, sem Jetpack Compose
- [osmdroid](https://github.com/osmdroid/osmdroid) (OpenStreetMap) para o mapa
  — não requer API key
- Busca de endereço via [Nominatim](https://nominatim.org/) (OpenStreetMap)
- `minSdk 26` (Android 8.0) / `targetSdk 34`

## Estrutura

```
app/src/main/java/com/pokeradar/fakegps/
├── MainActivity.kt              # tela única: mapa, busca, controles
├── FakeGpsApplication.kt        # configuração do osmdroid
├── location/
│   ├── MockLocationController.kt  # wrapper do LocationManager test provider
│   └── FakeLocationService.kt     # foreground service que mantém o mock ativo
├── ui/
│   └── JoystickView.kt          # view customizada do joystick analógico
├── geocode/
│   └── NominatimClient.kt       # busca de endereço (HTTP + JSON)
└── util/
    └── GeoMath.kt               # deslocamento lat/lon a partir de metros
```

## Build

Pré-requisitos: Android Studio (Koala ou mais recente) ou Android SDK
Command Line Tools com `compileSdk 34` instalado.

1. Copie `local.properties.example` para `local.properties` e ajuste
   `sdk.dir` para o caminho do seu Android SDK (o Android Studio faz isso
   automaticamente ao abrir o projeto).
2. `./gradlew assembleDebug` (ou abra o projeto direto no Android Studio e
   rode o app).

> Este ambiente de desenvolvimento remoto não tem acesso ao repositório
> Maven do Google (`dl.google.com`), então não foi possível rodar um build
> completo aqui. O código foi revisado manualmente (nomes de pacote, IDs de
> layout via ViewBinding, recursos `@string`/`@drawable`, assinaturas de API
> do Android). Rode `./gradlew assembleDebug` localmente ou no Android
> Studio para compilar e testar antes de publicar.

## Como usar no aparelho

1. Instale o app e conceda a permissão de localização quando solicitado.
2. Ative **Opções do desenvolvedor** em Ajustes > Sobre o telefone > toque 7x
   em "Número da versão".
3. Em Opções do desenvolvedor > **Selecionar app de localização fictícia**,
   escolha "PokeRadar Fake GPS". O app tem um botão que leva direto a essa
   tela (aparece automaticamente se você tentar iniciar o mock sem ter
   selecionado o app).
4. No app, toque no mapa (ou busque um endereço) para escolher o ponto e
   toque em **Iniciar**.
5. Toque no ícone de joystick para exibir o controle de movimento contínuo e
   arraste para simular deslocamento.
6. Toque em **Parar** (ou no botão "Parar" da notificação) para voltar à
   localização real.

## Aviso importante

- Isso é uma ferramenta de desenvolvedor: falsificar localização pode violar
  os Termos de Serviço de apps de terceiros (jogos baseados em localização,
  redes sociais, etc.) e resultar em banimento de conta — a responsabilidade
  é de quem usa o app, para os fins que escolher.
- Use apenas em dispositivos e contas que você possui ou tem autorização
  para testar. Não use para fraudar check-ins, burlar geobloqueio de
  serviços de terceiros ou qualquer finalidade que viole a lei local.
- O código usa exclusivamente a API pública de teste de localização do
  Android; nenhuma técnica de root, injeção ou evasão de detecção foi
  implementada.
