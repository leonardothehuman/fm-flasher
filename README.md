# Flash Masta para Android

Aplicativo para Neo Geo Pocket e Neo Geo Pocket Color. Requer Android 11 ou posterior, USB Host e um cabo de dados ou adaptador OTG. O filtro USB contempla o Neo Geo USB Flash Masta (`20A0:4256`) e o Neo Geo Link Masta (`20A0:4178`).

## Primeiro uso

1. Conecte o dispositivo USB e autorize o acesso no Android. Toque na seta circular da barra superior se precisar repetir a detecção.
2. Confira a versão do firmware, o número de slots e as capacidades em **Cartridge Info**. Um slot de 16 Mib comporta 2 MiB.
3. Antes da primeira gravação, use **Backup Entire Cartridge**. Em **Verify Entire Cartridge**, escolha o arquivo gerado para comparar a cópia com o cartucho.
4. Abra **Cartridge Info** e selecione o slot desejado. Use **Flash Game Data** ou abra o painel lateral pelo ícone de três linhas e toque em **Flash ROM**. Escolha uma ROM descompactada. Confira na confirmação os slots afetados e os jogos instalados. Se o arquivo exceder o slot, o app oferece gravar a partir do primeiro chip. Cancele se quiser preservar algum dos jogos listados.
5. Deixe o app aberto e o USB conectado até a mensagem final. A tela permanece ligada durante a leitura, a gravação e a verificação enquanto o app estiver visível. Cada setor é relido e comparado após a gravação. Para verificar novamente, use **Verify Game Data** com a mesma ROM.

**Cancel** termina o setor em andamento. Não desfaz setores já gravados. Se a operação for interrompida, o jogo pode ficar incompleto. Um backup de ROM contém os dados de todos os setores selecionados, inclusive os saves armazenados nesses setores.

## ROMs e saves

- O seletor de arquivos do Android abre ROMs binárias, incluindo `.ngp`, `.ngc` e `.ngpc`. A comparação considera os bytes presentes no arquivo. A gravação apaga somente os setores alcançados pela ROM e preenche o restante do último setor com `FF`.
- O nome sugerido para o backup vem do catálogo ou do título interno do jogo. A extensão é `.ngc` para Neo Geo Pocket Color, `.ngp` para Neo Geo Pocket e `.ngf` para saves. Se o cartucho inteiro contiver dois jogos independentes, o nome inclui os dois títulos e usa a extensão do primeiro jogo identificado. Você pode editar o nome antes de salvar.
- Como no desktop, **Backup Save Data** está disponível em cartuchos oficiais com setores desprotegidos. O Flash Masta não indica quais setores contêm o save. Use o backup da ROM para preservar tudo.
- **Restore Save Data** e **Verify Save Data** usam NGF versão `0x53`. Confira se o save corresponde ao jogo e ao destino. O formato não identifica o jogo. A restauração preserva os bytes fora dos intervalos do NGF e recusa setores protegidos.
- A gravação de ROM é desativada para cartuchos oficiais. O catálogo pode exibir **Unknown** para jogos sem correspondência. O nome interno aparece em **Cartridge Name** quando legível.
- O Flash Masta integrado é identificado pelo USB. Com o Link Masta externo, o app reconhece as assinaturas de cartucho `0x83` e `0x85`. O modo de programação é escolhido por chip.
- A partir da versão 1.2, a gravação da ROM no Flash Masta começa em `0x0` do chip selecionado, inclusive quando o chip indica proteção, como em `restore_cartridge_game_data` do desktop. Para setores sinalizados, o app confere se todos os bytes ficaram em `FF` após o apagamento. Se essa conferência falhar, interrompe a operação antes de programar o setor. Os setores anteriores já podem ter sido alterados.

## Desenvolvimento

O app usa a permissão `WAKE_LOCK` para manter a CPU ativa durante a leitura do arquivo e a transferência de dados. O bloqueio é liberado ao concluir cada etapa, inclusive em caso de cancelamento ou erro. Há um limite de segurança de 30 minutos por etapa para a CPU. A detecção automática de cartuchos não adquire o bloqueio.

Abra esta pasta no Android Studio com o SDK 37 ou use o wrapper no PowerShell.

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

O arquivo instalável fica em `app/build/outputs/apk/debug/app-debug.apk`. Os testes JVM em `CartridgeTest.kt` simulam os pacotes USB, os chips e os setores. Os testes Compose em `CartridgePanelTest.kt` usam dados simulados e podem ser executados com `connectedDebugAndroidTest` em um dispositivo de teste. Testes simulados não comprovam compatibilidade elétrica ou de firmware.

## Origem

Port em Kotlin e Jetpack Compose do Flash Masta de 7400 Circuits. O protocolo e os layouts seguem `../desktop/src/linkmasta`, `../desktop/src/cartridge` e `../desktop/src/ui/qt`. O ícone reutiliza a arte de `../desktop/res`. A licença GPLv3 do projeto original está em [LICENSE.txt](app/src/main/assets/LICENSE.txt).

O catálogo local [games.tsv](app/src/main/assets/games.tsv) usa os bytes 28 a 35 em hexadecimal, tamanho em bytes e título de `../desktop/tools/ngpgames.xml`. Quando há correspondência de ID e versão em `ngpcartinfo.xml`, o tamanho é a capacidade do cartucho. Nos demais casos é o tamanho do arquivo catalogado. A primeira correspondência do cabeçalho prevalece.
