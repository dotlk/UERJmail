# UERJMail

O UERJMail é um aplicativo móvel de e-mail criado por estudantes, para estudantes. Seu objetivo é facilitar o acompanhamento das mensagens institucionais pelos alunos.

O acesso ao webmail pelo navegador exige lembrar de abrir o site e, muitas vezes, entrar novamente na conta. Sem notificações, mensagens importantes podem passar despercebidas. O UERJMail reduz esse atrito: preserva a sessão no dispositivo enquanto ela for válida no SOGo e avisa quando encontra novas mensagens, para que o estudante acompanhe o e-mail da instituição na palma da mão. Com acesso mais simples e alertas, o app também busca aproximar os comunicados institucionais dos estudantes.

O app se conecta diretamente ao webmail institucional baseado em SOGo e reúne as funções esperadas de um cliente de e-mail móvel, sem depender de um servidor próprio do UERJMail.

## Funcionalidades

- Acesso às caixas de entrada, rascunhos, enviados, lixeira e lixo eletrônico.
- Leitura de mensagens, indicação de não lidas e filtro para mostrar somente não lidas.
- Favoritos salvos no SOGo e acessíveis pela seção **Salvos**.
- Escrita, resposta e edição de rascunhos, com destinatários Para, Cc e Cco.
- Inclusão e remoção de anexos em rascunhos.
- Exclusão de mensagens, recuperação da lixeira e esvaziamento da lixeira.
- Temas claro e escuro, com opção de acompanhar o tema do sistema no Android.
- Notificações periódicas de novas mensagens não lidas no Android, reduzindo a necessidade de lembrar de consultar o webmail. O Android pode adiar as verificações para economizar bateria.
- Cache offline no Android para mensagens sincronizadas e mensagens abertas pelo usuário.

## Tecnologias

| Tecnologia | Uso |
| --- | --- |
| Kotlin 2.2.20 | Linguagem |
| Compose Multiplatform 1.9.3 | Interface compartilhada |
| Ktor 3.3.3 | Comunicação HTTP com o SOGo, cookies e serialização JSON |
| Kotlinx Serialization | Modelos e respostas JSON |
| Room 2.7.2 | Cache local de e-mails no Android |
| Kotlin Symbol Processing (KSP) | Geração de código do Room |
| Android Gradle Plugin 8.11.1 | Build Android |

As versões são declaradas em `gradle/libs.versions.toml`.

## Arquitetura

O projeto tem um módulo Gradle, `composeApp`, organizado por source sets do Kotlin Multiplatform. As responsabilidades são agrupadas por área; o projeto não implementa uma arquitetura Clean Architecture formal.

### `commonMain`

Contém o código compartilhado: composição e navegação do app, telas Compose, modelos de domínio, parsing de respostas do SOGo, serviços remotos, contratos de sessão e cache offline e formatação de mensagens.

### `androidMain`

Contém integrações específicas do Android: `MainActivity`, persistência da sessão, banco Room, notificações agendadas pelo Android, WebView para mensagens HTML, seletor de anexos e visualizadores de arquivos.

### `iosMain`

Contém implementações específicas necessárias para compilar os alvos iOS configurados. Algumas são provisórias: o visualizador HTML informa que ainda não está implementado e o seletor de anexos não executa uma seleção. A aplicação para iOS ainda não está validada como uma experiência funcional completa.

### Camadas e fluxo de dados

- `ui`: telas e componentes Compose.
- `domain/model`: modelos usados pela interface e pelos serviços.
- `data/remote`: autenticação e operações HTTP do SOGo.
- `data/parser`: conversão das respostas do SOGo para os modelos do app.
- `data/offline`: contrato compartilhado de cache e sincronização; o armazenamento Room fica em `androidMain`.
- `data/session`: contrato compartilhado de sessão e implementações por plataforma.

As camadas mantêm separadas a interface, os modelos de e-mail, a interpretação dos dados recebidos e a comunicação com o serviço institucional. As integrações de sistema, como armazenamento local e notificações Android, ficam nos source sets específicos da plataforma.

## Integração com o SOGo

O aplicativo se conecta à instância institucional do SOGo. O login e as operações de e-mail usam endpoints HTTP, cookies de sessão e token CSRF. Não há um backend próprio entre o aplicativo e o webmail.

### Sincronização e uso offline

No Android, depois que a caixa de entrada é carregada com sucesso, a sincronização local é executada em segundo plano usando a lista obtida do SOGo. O cache é reconciliado com essa lista para remover mensagens que não estão mais na caixa e mantém mensagens recentes, dentro da janela de 30 dias, junto com seus detalhes disponíveis. Mensagens abertas em outras pastas também podem ser guardadas individualmente para leitura offline.

Anexos não são baixados automaticamente para o cache. Baixar ou abrir anexos exige conexão com a internet. Ao sair da conta, os dados locais dessa conta são apagados.

O Android também agenda verificações periódicas de mensagens novas. Esse mecanismo consulta o SOGo; não é uma notificação push do servidor, e o agendamento pode ser atrasado pelo sistema.

## Estrutura do projeto

```text
UERJMail/
├── composeApp/
│   └── src/
│       ├── commonMain/
│       │   ├── kotlin/com/uerjmail/
│       │   │   ├── data/
│       │   │   │   ├── offline/       # Contratos e sincronização do cache
│       │   │   │   ├── parser/        # Parsers de respostas do SOGo
│       │   │   │   ├── remote/        # Autenticação e serviços HTTP
│       │   │   │   └── session/       # Contratos de sessão
│       │   │   ├── domain/model/      # Modelos de domínio
│       │   │   ├── ui/                # Telas e componentes compartilhados
│       │   │   ├── App.kt             # Coordenação de sessão e navegação
│       │   │   └── UerjMailTheme.kt   # Tema da interface
│       │   └── composeResources/      # Recursos compartilhados
│       ├── androidMain/
│       │   ├── kotlin/com/uerjmail/   # Activity e integrações Android
│       │   └── res/                   # Manifesto, ícones e configuração Android
│       ├── iosMain/                   # Implementações específicas de iOS
│       ├── commonTest/                # Testes compartilhados
│       └── androidUnitTest/           # Testes unitários Android
├── gradle/
│   └── libs.versions.toml             # Catálogo de dependências e versões
├── build.gradle.kts                   # Configuração Gradle da raiz
└── settings.gradle.kts                # Módulos e repositórios Gradle
```

## Executar e testar

É necessário ter JDK 17 e Android SDK instalados. Para compilar a versão debug no Windows:

```powershell
.\gradlew.bat :composeApp:assembleDebug
```

Para instalar em um dispositivo Android conectado com depuração USB ativa:

```powershell
.\gradlew.bat :composeApp:installDebug
```

Para executar os testes unitários configurados:

```powershell
.\gradlew.bat :composeApp:testDebugUnitTest
```

## Estado do projeto

- **Android:** é a plataforma trabalhada atualmente. O build debug, os testes unitários e a instalação em aparelho Android foram verificados. As operações de e-mail dependem da disponibilidade do SOGo e de uma conta válida.
- **iOS:** os alvos `iosArm64` e `iosSimulatorArm64` estão declarados no Gradle, mas não foram validados como aplicativo funcional. Há integrações de interface ainda provisórias, incluindo visualização HTML e seleção de anexos.
- **Servidor:** o aplicativo depende de uma instância institucional do SOGo; não oferece um serviço de e-mail independente.

## Licença

O código-fonte do projeto é licenciado sob a **GNU General Public License v3.0 only (GPL-3.0-only)**. Consulte o arquivo [`LICENSE`](LICENSE) para os termos completos. A GPLv3 permite uso comercial, modificação e redistribuição; quando uma versão modificada é distribuída, as condições de copyleft da licença também se aplicam.

A licença do código não concede direitos sobre marcas, logotipos ou outros materiais de terceiros. Esses assets permanecem sujeitos aos direitos, licenças ou autorizações de seus respectivos titulares.
