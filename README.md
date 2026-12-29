# Chamados TI — CLI em Java

Aplicação didática de linha de comando para registrar e acompanhar chamados de suporte de TI. A interface e as mensagens estão em português brasileiro; os registros são salvos localmente em arquivo binário, sem serviços externos, rede ou bibliotecas de terceiros.

> **Transparência:** Projeto pessoal de estudo atual, criado com assistência de inteligência artificial, inspirado nos conteúdos da graduação em Análise e Desenvolvimento de Sistemas de Guilherme Lobo de Oliveira na FMU. Não é trabalho entregue à FMU nem projeto oficial ou endossado pela instituição.

O projeto não atribui experiência profissional, autoria anterior ou vínculo institucional. Os nomes e problemas nos exemplos abaixo são fictícios.

## Requisitos

- JDK 17 ou superior (inclui `java` e `javac` no `PATH`). O código usa recursos compatíveis com Java 17.
- Linux, macOS ou Windows com shell apropriado (`sh` para os scripts; no Windows, execute os comandos `javac`/`java` descritos abaixo ou use WSL).

Não é necessário Maven, Gradle, internet ou instalar dependências.

## Compilar e executar

Na pasta do projeto:

```sh
sh build.sh
sh run.sh ajuda
```

Para executar diretamente depois de compilar:

```sh
java -cp build/classes br.com.guilherme.chamados.ChamadosApp ajuda
```

Os scripts usam somente ferramentas do JDK e escrevem seus artefatos no diretório `build/` deste projeto.

## Exemplos fictícios

Registrar um chamado (prioridade padrão: `NORMAL`):

```sh
sh run.sh registrar --titulo "VPN desconecta" --descricao "A conexão cai ao acessar o ambiente de testes." --solicitante "Ana Exemplo" --prioridade ALTA
```

Listar todos ou combinar filtros:

```sh
sh run.sh listar
sh run.sh listar --status ABERTO --prioridade ALTA
sh run.sh buscar --termo "conexao" --status ABERTO
```

A busca textual ignora maiúsculas/minúsculas e acentos, e considera título, descrição e solicitante.

Alterar status, prioridade ou substituir a descrição (use o ID completo mostrado pelo comando):

```sh
sh run.sh status ID_DO_CHAMADO EM_ANDAMENTO
sh run.sh prioridade ID_DO_CHAMADO CRITICA
sh run.sh descrever ID_DO_CHAMADO --texto "A equipe de rede está analisando a conexão."
```

Status aceitos: `ABERTO`, `EM_ANDAMENTO`, `AGUARDANDO`, `RESOLVIDO`, `FECHADO`.

Prioridades aceitas: `BAIXA`, `NORMAL`, `ALTA`, `CRITICA`. Valores também aceitam espaço ou hífen no lugar de `_` (por exemplo, `EM ANDAMENTO`). Aspas são necessárias para argumentos com espaços no shell.

## Exemplo visual

![Exemplo de execução do CLI em um terminal](docs/exemplo-execucao.svg)

A ilustração reproduz trechos de uma execução local real com dados totalmente fictícios; representa a saída do terminal, não uma interface gráfica.

## Persistência e segurança local

Por padrão, os dados ficam em `~/.chamados-ti/chamados.dat` (no perfil do usuário que executa o programa). O formato é binário versionado, sem conteúdo executável. Diretório e arquivos recebem permissões POSIX somente para o proprietário (`0700` e `0600`) quando o sistema suporta POSIX. Escritas usam arquivo temporário no mesmo diretório e substituição atômica quando disponível; um arquivo de bloqueio evita gravações simultâneas conflitantes entre processos. Links simbólicos para o arquivo de dados e de bloqueio são recusados. Arquivo truncado, corrompido ou de versão desconhecida gera erro — não é silenciosamente apagado.

Para escolher outro arquivo de dados:

```sh
java -Dchamados.arquivo="$HOME/meus-dados/chamados.dat" -cp build/classes br.com.guilherme.chamados.ChamadosApp listar
```

O caminho alternativo também deve ser protegido pelo usuário e pelo sistema operacional. Em sistemas sem permissões POSIX (incluindo Windows), aplicam-se as ACLs e permissões configuradas na conta do sistema. O conteúdo não é criptografado: não registre senhas, tokens, dados pessoais sensíveis ou informações confidenciais de produção. Faça cópias de segurança do arquivo se os dados forem importantes.

## Testes automatizados

```sh
sh test.sh
```

Os testes são executáveis Java próprios, sem JUnit ou outra dependência. Cobrem validação, enums, persistência/reabertura, atualizações, busca/filtros, erros, arquivo corrompido, link simbólico quando suportado e permissões POSIX. Um resultado esperado termina com `OK — ... verificações passaram.`

## Limitações conhecidas

- Ferramenta didática para um único usuário e arquivos locais; não é uma solução de service desk, ITSM ou operação corporativa.
- Sem interface gráfica, API, autenticação, criptografia, anexos, notificações, auditoria ou integração com outros sistemas.
- O bloqueio protege gravações concorrentes, mas não fornece backup, replicação ou recuperação garantida contra falha física/disco cheio; em sistemas sem suporte a substituição atômica, usa substituição comum.
- Alterar a descrição substitui o texto anterior; o histórico de mudanças não é mantido.
- Os estados e prioridades são fixos e não há regras de transição, SLA, atribuição a técnicos ou controle de acesso por chamado.
- A proteção depende das permissões do sistema e da conta que executa o programa; dados em texto descritivo podem ser sensíveis mesmo armazenados em formato binário.
