# Declarações para App content

Use estas indicações para preencher os formulários do Play Console com base no bundle de release do FM Flasher. Confira as perguntas exibidas na conta e avalie as respostas com o mesmo binário que será enviado.

| Campo | Resposta ou informação de apoio |
| --- | --- |
| Privacy policy | Informe a URL pública do HTML em `privacy/`. O texto também está disponível no menu **Privacy policy**, mesmo sem conexão USB. |
| App access | Sem credenciais. As operações principais dependem de hardware USB compatível. Inclua as instruções em inglês de `app-access-en.txt` no campo disponível para revisão. |
| Ads | O app não contém anúncios. |
| Data safety | A resposta proposta é que o app não coleta nem compartilha dados de usuário nos termos da ficha. ROMs, saves e metadados do cartucho são tratados no aparelho. A leitura e gravação via seletor de arquivos são solicitadas pelo usuário. Se ele escolher um provedor de nuvem, os arquivos ficam sujeitos às regras desse provedor. Confira se o bundle final corresponde a este comportamento antes de enviar a declaração. |
| Account creation and deletion | O app não oferece criação de conta. |
| Content rating | Preencha o questionário IARC como um utilitário. O app não inclui jogos, conteúdo de jogos jogável, anúncios, compras ou comunicação entre usuários. A classificação é atribuída pelo questionário. |
| Target audience | Defina as faixas etárias conforme o público pretendido. O app é uma ferramenta para operar cartuchos e não inclui recursos voltados a crianças. |
| Permissions | A permissão `WAKE_LOCK` mantém o processador ativo durante operações. O acesso USB é autorizado pelo sistema para o dispositivo conectado. Os arquivos são escolhidos pelo usuário no seletor do Android. |
| Outras declarações | Se o Console perguntar sobre recursos financeiros, de saúde, governamentais ou serviços em primeiro plano, verifique a pergunta específica. O app atual não inclui esses recursos. |

Documentação oficial para [preparar o app para revisão](https://support.google.com/googleplay/android-developer/answer/9859455), [preencher Data safety](https://support.google.com/googleplay/android-developer/answer/10787469) e [publicar a política de privacidade](https://support.google.com/googleplay/android-developer/answer/10144311).
