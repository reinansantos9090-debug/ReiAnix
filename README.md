# ReiAnix Local

ReiAnix é uma biblioteca Android nativa para organizar e reproduzir vídeos de anime armazenados localmente. A aplicação usa Kotlin, Jetpack Compose, SQLite e Media3. Os arquivos de vídeo permanecem no dispositivo; o AniList é utilizado para metadados e capas.

## Ambiente de desenvolvimento

- JDK 17
- Android SDK Platform 36 e Build Tools 36.0.0
- Gradle 8.11.1 instalado no ambiente

O projeto Android independente fica em `android/`. O repositório não inclui Gradle Wrapper; os comandos abaixo usam a instalação local de Gradle.

## Compilar

Para gerar o APK release:

```bash
gradle -p android --no-daemon :app:assembleRelease
```

Para compilar o Kotlin de release e executar os testes unitários locais:

```bash
gradle -p android --no-daemon :app:compileReleaseKotlin
```

O workflow oficial **Build ReiAnix Android APK** compila o APK diretamente por Gradle, valida o Manifest, as classes nativas no DEX, o contrato SQLite v29 e a ausência de payloads de runtimes não nativos. O asset comprimido `android/app/src/main/assets/native-sqlite-contract-v29.json.gz` é a origem versionada do contrato SQLite utilizado pelo aplicativo.

## Aplicativo Android

O launcher é `MainActivity : ComponentActivity()`; `ReiAnixApplication : Application()` mantém os serviços e o bootstrap nativos. As telas são Compose, a persistência usa o SQLite canônico e a reprodução local usa Media3.

O app descobre vídeos por MediaStore, pela pasta escolhida via Storage Access Framework (SAF) ou pelo acesso amplo ao armazenamento compartilhado quando autorizado pelo usuário. O acesso a uma pasta pode ser concedido ou revogado nas Configurações do Android; o app não solicita acesso a contatos, SMS, localização, câmera, microfone, Gmail ou Drive.

O player inclui retomada de progresso, velocidade de 0,5x a 2x, ajuste de imagem, autoplay do próximo episódio e timer de sono. A compatibilidade com arquivos, codecs e permissões reais deve ser validada no dispositivo Android de destino.

## Identidade Android e atualização

O identificador definitivo para a Google Play é `com.reianix.app`. O namespace Kotlin permanece `com.reianix.reianix_local`. A alteração do identificador cria uma instalação separada no Android; não é uma atualização direta da instalação anterior. Antes de remover a versão antiga, exporte o backup para uma pasta compartilhada, instale a nova versão, restaure o backup e conceda novamente o acesso às pastas. Os vídeos armazenados em pastas compartilhadas permanecem no dispositivo; arquivos privados da instalação antiga não são transferidos automaticamente. Faça login novamente se necessário. Evite manter as duas instalações ativas ao autenticar o AniList, pois ambas podem registrar o mesmo callback. A chave de assinatura existente é preservada.

## Login Google opcional

O login Android usa Credential Manager. O workflow de release aceita o Web Client ID público pela variável de repositório `REIANIX_GOOGLE_WEB_CLIENT_ID` (ou secret com o mesmo nome). Não armazene client secrets ou tokens no repositório ou no APK. Sem o identificador, o aplicativo permanece compilável e informa que o login precisa ser configurado.

## Privacidade e dados

O catálogo, as preferências, o progresso e o cache local são mantidos no armazenamento privado do aplicativo. Os vídeos locais não são enviados para servidores; as solicitações de metadados/capas usam os serviços correspondentes.

## Contato oficial e documentos legais

Suporte, privacidade (LGPD) e direitos autorais: [reianix.oficial@gmail.com](mailto:reianix.oficial@gmail.com).

- [Política de privacidade](https://reinansantos9090-debug.github.io/ReiAnix-Legal/privacy.html)
- [Termos de uso](https://reinansantos9090-debug.github.io/ReiAnix-Legal/terms.html)

Os documentos também estão disponíveis offline em Configurações → Sobre. Consulte [as instruções de publicação](docs/PLAY_LEGAL_PUBLICATION.md) para manter a publicação no repositório público separado ReiAnix-Legal.

## Licença

O ReiAnix é distribuído sob a Apache License 2.0. Consulte [LICENSE](LICENSE) para os termos completos.

Copyright © 2026 Reinan Santos.

## Serviços externos e avisos

Os créditos e as condições aplicáveis aos serviços estão em [Créditos de APIs](android/app/src/main/assets/licenses/external_services.txt). A tela Sobre → Licenças mantém os textos locais e oferece os avisos gerados a partir das dependências do APK. Sinopses e legendas textuais podem ser traduzidas automaticamente no dispositivo pelo Google Translate, por meio do ML Kit ([documentação](https://developers.google.com/ml-kit/language/translation)). Os modelos são baixados sob demanda, inclusive em dados móveis, e reaproveitados offline. O texto original permanece disponível quando não for possível traduzir. Não há uma cota diária de tradução de texto do MyMemory; entradas legadas podem ser lidas sem novas requisições a esse serviço.
