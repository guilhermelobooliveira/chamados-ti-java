package br.com.guilherme.chamados;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/** Suíte sem framework: falha com AssertionError e termina com código diferente de zero. */
public final class ChamadosAppTest {
    private static int verificacoes;
    private ChamadosAppTest() {}

    public static void main(String[] args) throws Exception {
        Path temporario = Files.createTempDirectory("chamados-ti-test-");
        ChamadoStore store = new ChamadoStore(temporario.resolve("dados/chamados.dat"));
        try {
            validarModelo();
            validarRegistroEPersistencia(store);
            validarFiltrosEComandos(store);
            validarDadosCorrompidos(temporario.resolve("corrompido.dat"));
            validarLinkSimbolico(temporario);
            System.out.println("OK — " + verificacoes + " verificações passaram.");
        } finally {
            apagar(temporario);
        }
    }

    private static void validarModelo() {
        Chamado c = Chamado.novo("  Impressora  ", "Papel preso", "Ana", Chamado.Prioridade.parse("crítica"));
        igual("Impressora", c.titulo(), "remove espaços externos");
        igual(Chamado.Status.ABERTO, c.status(), "novo começa aberto");
        igual(Chamado.Prioridade.CRITICA, c.prioridade(), "prioridade com acento");
        igual(Chamado.Status.EM_ANDAMENTO, Chamado.Status.parse("em andamento"), "status com espaços");
        falha(() -> Chamado.novo(" ", "x", "y", Chamado.Prioridade.NORMAL), "título vazio rejeitado");
        falha(() -> Chamado.novo("x".repeat(121), "x", "y", Chamado.Prioridade.NORMAL), "limite de título");
        falha(() -> Chamado.Status.parse("inexistente"), "enum inválido rejeitado");
    }

    private static void validarRegistroEPersistencia(ChamadoStore store) throws Exception {
        Chamado c = Chamado.novo("Acesso VPN", "VPN desconecta ao entrar", "Rafa", Chamado.Prioridade.ALTA);
        store.registrar(c);
        igual(1, store.listar().size(), "registro persistido");
        igual(c.id(), new ChamadoStore(store.caminhoArquivo()).listar().get(0).id(), "registro reaberto do disco");
        Chamado atualizado = store.alterar(c.id(), x -> x.comStatus(Chamado.Status.EM_ANDAMENTO));
        igual(Chamado.Status.EM_ANDAMENTO, atualizado.status(), "alteração de status");
        igual(Chamado.Prioridade.CRITICA, store.alterar(c.id(), x -> x.comPrioridade(Chamado.Prioridade.CRITICA)).prioridade(), "alteração de prioridade");
        igual("VPN voltou", store.alterar(c.id(), x -> x.comDescricao("VPN voltou")).descricao(), "alteração de descrição");
        falha(() -> store.alterar("id-inexistente", x -> x), "ID desconhecido rejeitado");
        if (Files.getFileStore(store.caminhoArquivo()).supportsFileAttributeView("posix")) {
            igual("rw-------", modoPosix(store.caminhoArquivo()), "permissão restrita no arquivo");
            igual("rwx------", modoPosix(store.caminhoArquivo().getParent()), "permissão restrita no diretório");
        }
    }

    private static String modoPosix(Path p) throws Exception {
        var perms = Files.getPosixFilePermissions(p);
        StringBuilder s = new StringBuilder();
        for (var bit : List.of(java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                java.nio.file.attribute.PosixFilePermission.OWNER_WRITE,
                java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE,
                java.nio.file.attribute.PosixFilePermission.GROUP_READ,
                java.nio.file.attribute.PosixFilePermission.GROUP_WRITE,
                java.nio.file.attribute.PosixFilePermission.GROUP_EXECUTE,
                java.nio.file.attribute.PosixFilePermission.OTHERS_READ,
                java.nio.file.attribute.PosixFilePermission.OTHERS_WRITE,
                java.nio.file.attribute.PosixFilePermission.OTHERS_EXECUTE)) s.append(perms.contains(bit) ? switch (bit) {
                    case OWNER_READ, GROUP_READ, OTHERS_READ -> "r";
                    case OWNER_WRITE, GROUP_WRITE, OTHERS_WRITE -> "w";
                    default -> "x";
                } : "-");
        return s.toString();
    }

    private static void validarFiltrosEComandos(ChamadoStore store) throws Exception {
        Chamado outro = Chamado.novo("Email indisponível", "Falha no correio", "João", Chamado.Prioridade.BAIXA);
        store.registrar(outro);
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        ByteArrayOutputStream erros = new ByteArrayOutputStream();
        int codigo = ChamadosApp.executar(new String[]{"buscar", "--termo", "vpn"}, store,
                new PrintStream(saida, true, StandardCharsets.UTF_8), new PrintStream(erros, true, StandardCharsets.UTF_8));
        igual(0, codigo, "buscar retorna sucesso");
        contem(saida.toString(StandardCharsets.UTF_8), "Acesso VPN", "busca sem diferenciar maiúsculas");
        naoContem(saida.toString(StandardCharsets.UTF_8), "Email indisponível", "busca filtra resultados");

        saida.reset(); erros.reset();
        codigo = ChamadosApp.executar(new String[]{"listar", "--status", "EM_ANDAMENTO", "--prioridade", "CRITICA"}, store,
                new PrintStream(saida, true, StandardCharsets.UTF_8), new PrintStream(erros, true, StandardCharsets.UTF_8));
        igual(0, codigo, "filtros combinados executam");
        contem(saida.toString(StandardCharsets.UTF_8), "Acesso VPN", "filtros combinados mantêm correspondência");
        naoContem(saida.toString(StandardCharsets.UTF_8), "Email indisponível", "filtros combinados removem divergentes");

        erros.reset();
        codigo = ChamadosApp.executar(new String[]{"registrar", "--titulo", "sem descrição"}, store,
                new PrintStream(saida, true, StandardCharsets.UTF_8), new PrintStream(erros, true, StandardCharsets.UTF_8));
        igual(2, codigo, "comando inválido retorna erro");
        contem(erros.toString(StandardCharsets.UTF_8), "--descricao", "erro aponta campo faltante");

        saida.reset(); erros.reset();
        codigo = ChamadosApp.executar(new String[]{"buscar", "--termo", "registro-inexistente"}, store,
                new PrintStream(saida, true, StandardCharsets.UTF_8), new PrintStream(erros, true, StandardCharsets.UTF_8));
        igual(0, codigo, "busca vazia retorna sucesso");
        contem(saida.toString(StandardCharsets.UTF_8), "Nenhum chamado encontrado", "busca vazia explica resultado");

        erros.reset();
        codigo = ChamadosApp.executar(new String[]{"buscar", "--termo", " "}, store,
                new PrintStream(saida, true, StandardCharsets.UTF_8), new PrintStream(erros, true, StandardCharsets.UTF_8));
        igual(2, codigo, "termo vazio é inválido");
        contem(erros.toString(StandardCharsets.UTF_8), "não pode ficar vazio", "termo vazio explica validação");
    }

    private static void validarDadosCorrompidos(Path caminho) throws Exception {
        Files.write(caminho, new byte[]{1, 2, 3, 4});
        falha(() -> new ChamadoStore(caminho).listar(), "arquivo corrompido nunca tratado como vazio");
    }

    private static void validarLinkSimbolico(Path diretorio) throws Exception {
        Path real = diretorio.resolve("real.dat");
        new ChamadoStore(real).listar();
        Path link = diretorio.resolve("link.dat");
        try {
            Files.createSymbolicLink(link, real.getFileName());
            falha(() -> new ChamadoStore(link).listar(), "link simbólico recusado");
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException e) {
            System.out.println("Nota: teste de link simbólico ignorado neste sistema.");
        }
    }

    private static void apagar(Path raiz) throws Exception {
        if (!Files.exists(raiz)) return;
        try (var caminhos = Files.walk(raiz)) {
            for (Path p : caminhos.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }

    private static void igual(Object esperado, Object real, String nome) {
        verificacoes++;
        if (!java.util.Objects.equals(esperado, real)) throw new AssertionError(nome + ": esperado <" + esperado + ">, obtido <" + real + ">");
    }
    private static void contem(String valor, String parte, String nome) {
        verificacoes++;
        if (!valor.contains(parte)) throw new AssertionError(nome + ": não encontrou <" + parte + ">");
    }
    private static void naoContem(String valor, String parte, String nome) {
        verificacoes++;
        if (valor.contains(parte)) throw new AssertionError(nome + ": encontrou inesperadamente <" + parte + ">");
    }
    private static void falha(Checked acao, String nome) {
        verificacoes++;
        try { acao.run(); } catch (Exception esperado) { return; }
        throw new AssertionError(nome + ": era esperada uma exceção");
    }
    @FunctionalInterface private interface Checked { void run() throws Exception; }
}
