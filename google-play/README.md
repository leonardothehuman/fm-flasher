# Publicação do FM Flasher no Google Play

Pacote preparado para `com.heavyplume.fmflasher`, versão `1.8` (`versionCode 12`). A ficha principal está em inglês dos EUA para acompanhar o idioma da interface. A categoria sugerida é **Tools**. O e-mail de suporte fornecido para a ficha é `heavyplymesupport@gmail.com`.

## Ficha da loja

| Campo | Arquivo ou valor |
| --- | --- |
| Nome, descrição curta e descrição completa | [Textos da ficha em inglês](store-listing/en-US/) |
| Ícone da loja | [PNG de 512 × 512](graphics/app-icon.png) |
| Imagem de destaque | [PNG de 1.024 × 500](graphics/feature-graphic.png) |
| Capturas de celular | [Quatro capturas em ordem sugerida](graphics/phone/) |
| Capturas de tablet de 7 polegadas | [Quatro capturas de 1.920 × 1.080](graphics/tablet-7-inch/) |
| Capturas de tablet de 10 polegadas | [Quatro capturas de 2.560 × 1.440](graphics/tablet-10-inch/) |
| Textos alternativos | [Textos em inglês](store-listing/en-US/image-alt-text.md) |
| Notas da versão | [Texto em inglês](store-listing/en-US/release-notes.txt) |
| E-mail de suporte | `heavyplymesupport@gmail.com` |

As capturas foram renderizadas a partir da interface Compose do app em um Android simulado. As telas com cartucho conectado usam dados de demonstração, sem ROMs ou jogos de terceiros. As duas séries de tablet são PNGs sem transparência, em paisagem (16:9). Envie cada série para o respectivo campo em **Main store listing → Graphics**. Consulte os [requisitos de imagens do Google Play](https://support.google.com/googleplay/android-developer/answer/9866151) e os [limites de texto e campos da ficha](https://support.google.com/googleplay/android-developer/answer/9859152).

## Envio no Play Console

1. Crie a ficha para `com.heavyplume.fmflasher`, selecione o idioma principal e copie os textos e imagens acima.
2. Hospede [a política de privacidade em HTML](privacy/index.html) em uma URL pública, acessível sem login e sem restrição geográfica. Cole a URL no campo da política. O mesmo texto está disponível no app em **Menu → Privacy policy**. O [Markdown original](../PRIVACY_POLICY.md) é a fonte da política. Atualize a página pública quando o Markdown mudar. Consulte a [política de dados do Google Play](https://support.google.com/googleplay/android-developer/answer/10144311).
3. Preencha [as declarações de App content](app-content/declarations.md) e use [as instruções de acesso](app-content/app-access-en.txt) para explicar o requisito de hardware à equipe de revisão. Se a equipe solicitar uma demonstração, grave o fluxo com um cartucho de teste real.
4. Gere um bundle assinado em **Build → Generate Signed Bundle / APK → Android App Bundle** no Android Studio. Use o certificado de upload que ficará associado ao app e configure o Play App Signing no Console. O bundle gerado por `bundleRelease` no projeto atual fica em `app/build/outputs/bundle/release/app-release.aab`, ainda sem assinatura de upload. Consulte a [documentação de assinatura](https://developer.android.com/studio/publish/app-signing).
5. Envie o bundle assinado a uma faixa de testes e valide a detecção, o backup e a gravação em um aparelho Android com hardware compatível. Se a conta for pessoal e tiver sido criada após 13 de novembro de 2023, o Google Play exige um teste fechado com pelo menos 12 participantes inscritos continuamente por 14 dias antes do pedido de acesso à produção. Consulte os [requisitos de teste](https://support.google.com/googleplay/android-developer/answer/14151465).
6. Conclua a verificação da conta e as declarações adicionais exibidas pelo Console. Defina países, preço e público conforme a publicação pretendida. Ao distribuir o binário, publique a revisão correspondente do código-fonte Android e indique onde encontrá-la junto ao download. Registre a origem do port e mantenha os créditos. Consulte os [avisos do projeto](../NOTICE.md) e a [seção 6 da GPLv3](../LICENSE.txt).

O release do projeto tem `minSdk 30`, `targetSdk 37` e exige USB Host. O alvo supera o mínimo de API 36 publicado para novos apps Android. Os segmentos carregáveis das bibliotecas nativas do bundle foram verificados com alinhamento de 16 KB. Consulte [os requisitos de API do Google Play](https://support.google.com/googleplay/android-developer/answer/11926878) e [a documentação de páginas de 16 KB](https://developer.android.com/guide/practices/page-sizes).

O build de release usa R8 para reduzir, otimizar e ofuscar o DEX. Arquive o `app/build/outputs/mapping/release/mapping.txt` de cada versão distribuída junto ao bundle correspondente para interpretar os relatórios de falha. Consulte a [documentação de otimização DEX do Google Play](https://developer.android.com/google/play/vitals/code-optimization).

O release usa `ndk.debugSymbolLevel = "SYMBOL_TABLE"` para incluir no AAB os símbolos nativos disponíveis. A biblioteca `libandroidx.graphics.path.so`, fornecida pelo AndroidX, já vem sem a tabela completa de símbolos. Para esse binário, o Gradle não consegue recuperar os símbolos removidos e o Play Console pode continuar exibindo o aviso. Para simbolicar falhas nessa biblioteca, são necessários os símbolos do mesmo binário distribuído. Consulte a [documentação de símbolos nativos do Android](https://developer.android.com/build/include-native-symbols).
