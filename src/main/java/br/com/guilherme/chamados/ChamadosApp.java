package br.com.guilherme.chamados;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Interface de linha de comando em português brasileiro. */
public final class ChamadosApp {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.systemDefault());
    private ChamadosApp() {}

    public static void main(String[] args) {
        Path caminho = Path.of(System.getProperty("chamados.arquivo",
                Path.of(System.getProperty("user.home"), ".chamados-ti", "chamados.dat").toString()));
        int codigo = executar(args, new ChamadoStore(caminho), System.out, System.err);
        if (codigo != 0) System.exit(codigo);
    }

    static int executar(String[] args, ChamadoStore store, PrintStream out, PrintStream err) {
        if (args.length == 0 || args[0].equalsIgnoreCase("ajuda") || args[0].equalsIgnoreCase("--ajuda")
                || args[0].equalsIgnoreCase("--help")) {
            out.print(ajuda());
            return 0;
        }
        try {
            String comando = args[0].toLowerCase(Locale.ROOT);
            String[] resto = Arrays.copyOfRange(args, 1, args.length);
            switch (comando) {
                case "registrar" -> registrar(resto, store, out);
                case "listar" -> listar(resto, store, out);
                case "buscar", "pesquisar" -> buscar(resto, store, out);
                case "status" -> mudarStatus(resto, store, out);
                case "prioridade" -> mudarPrioridade(resto, store, out);
                case "descrever" -> mudarDescricao(resto, store, out);
                default -> throw new IllegalArgumentException("comando desconhecido: " + args[0] + ". Use 'ajuda'.");
            }
            return 0;
        } catch (IllegalArgumentException | IOException e) {
            err.println("Erro: " + e.getMessage());
            return 2;
        }
    }

    private static void registrar(String[] args, ChamadoStore store, PrintStream out) throws IOException {
        Map<String, String> op = opcoes(args, SetObrigatoria.REGISTRAR);
        Chamado chamado = Chamado.novo(obrigatorio(op, "titulo"), obrigatorio(op, "descricao"),
                obrigatorio(op, "solicitante"), op.containsKey("prioridade")
                        ? Chamado.Prioridade.parse(op.get("prioridade")) : Chamado.Prioridade.NORMAL);
        store.registrar(chamado);
        out.println("Chamado registrado com sucesso.");
        imprimir(chamado, out);
    }

    private static void listar(String[] args, ChamadoStore store, PrintStream out) throws IOException {
        Map<String, String> op = opcoes(args, SetObrigatoria.FILTROS);
        imprimirResultados(filtrar(store.listar(), op), out);
    }

    private static void buscar(String[] args, ChamadoStore store, PrintStream out) throws IOException {
        Map<String, String> op = opcoes(args, SetObrigatoria.FILTROS);
        if (!op.containsKey("termo") && !op.containsKey("status") && !op.containsKey("prioridade")) {
            throw new IllegalArgumentException("informe --termo, --status ou --prioridade para pesquisar");
        }
        imprimirResultados(filtrar(store.listar(), op), out);
    }

    private static void imprimirResultados(List<Chamado> resultados, PrintStream out) {
        if (resultados.isEmpty()) out.println("Nenhum chamado encontrado.");
        else resultados.forEach(c -> imprimir(c, out));
    }

    private static void mudarStatus(String[] args, ChamadoStore store, PrintStream out) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("uso: status <ID> <ABERTO|EM_ANDAMENTO|AGUARDANDO|RESOLVIDO|FECHADO>");
        Chamado.Status status = Chamado.Status.parse(args[1]);
        imprimir(store.alterar(args[0], c -> c.comStatus(status)), out);
    }

    private static void mudarPrioridade(String[] args, ChamadoStore store, PrintStream out) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("uso: prioridade <ID> <BAIXA|NORMAL|ALTA|CRITICA>");
        Chamado.Prioridade prioridade = Chamado.Prioridade.parse(args[1]);
        imprimir(store.alterar(args[0], c -> c.comPrioridade(prioridade)), out);
    }

    private static void mudarDescricao(String[] args, ChamadoStore store, PrintStream out) throws IOException {
        if (args.length < 3 || !args[1].equals("--texto")) {
            throw new IllegalArgumentException("uso: descrever <ID> --texto \"nova descrição completa\"");
        }
        String texto = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        imprimir(store.alterar(args[0], c -> c.comDescricao(texto)), out);
    }

    private static List<Chamado> filtrar(List<Chamado> chamados, Map<String, String> op) {
        String termo = normalizar(op.getOrDefault("termo", ""));
        Chamado.Status status = op.containsKey("status") ? Chamado.Status.parse(op.get("status")) : null;
        Chamado.Prioridade prioridade = op.containsKey("prioridade") ? Chamado.Prioridade.parse(op.get("prioridade")) : null;
        return chamados.stream()
                .filter(c -> status == null || c.status() == status)
                .filter(c -> prioridade == null || c.prioridade() == prioridade)
                .filter(c -> termo.isEmpty() || normalizar(c.titulo() + " " + c.descricao() + " " + c.solicitante()).contains(termo))
                .sorted(Comparator.comparing(Chamado::criadoEm).reversed())
                .toList();
    }

    private static String normalizar(String valor) {
        return Normalizer.normalize(valor, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).strip();
    }

    private static Map<String, String> opcoes(String[] args, SetObrigatoria conjunto) {
        Map<String, String> valores = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String chave = args[i];
            if (!chave.startsWith("--") || chave.length() == 2) throw new IllegalArgumentException("opção inválida: " + chave);
            chave = chave.substring(2).toLowerCase(Locale.ROOT);
            if (!conjunto.permitidas.contains(chave)) throw new IllegalArgumentException("opção desconhecida: --" + chave);
            if (i + 1 >= args.length || args[i + 1].startsWith("--")) throw new IllegalArgumentException("valor ausente para --" + chave);
            if (valores.putIfAbsent(chave, args[++i]) != null) throw new IllegalArgumentException("opção repetida: --" + chave);
        }
        if (valores.containsKey("termo") && valores.get("termo").isBlank()) {
            throw new IllegalArgumentException("--termo não pode ficar vazio");
        }
        if (conjunto == SetObrigatoria.REGISTRAR) {
            for (String campo : List.of("titulo", "descricao", "solicitante")) {
                if (!valores.containsKey(campo)) throw new IllegalArgumentException("campo obrigatório: --" + campo);
            }
        }
        return valores;
    }

    private static String obrigatorio(Map<String, String> op, String campo) { return op.get(campo); }

    private static void imprimir(Chamado c, PrintStream out) {
        out.printf("ID: %s%nTítulo: %s%nDescrição: %s%nSolicitante: %s%nPrioridade: %s%nStatus: %s%nCriado em: %s%nAtualizado em: %s%n%n",
                c.id(), c.titulo(), c.descricao(), c.solicitante(), c.prioridade(), c.status(),
                DATA.format(c.criadoEm()), DATA.format(c.atualizadoEm()));
    }

    private static String ajuda() {
        return "Chamados TI — CLI local para estudo%n".formatted()
                + "Uso: java -jar build/chamados-ti.jar <comando> [opções]%n".formatted()
                + "  registrar --titulo \"...\" --descricao \"...\" --solicitante \"...\" [--prioridade NORMAL]%n".formatted()
                + "  listar [--status ABERTO] [--prioridade ALTA] [--termo rede]%n".formatted()
                + "  buscar --termo \"VPN\" [--status ABERTO] [--prioridade CRITICA]%n".formatted()
                + "  status <ID> <ABERTO|EM_ANDAMENTO|AGUARDANDO|RESOLVIDO|FECHADO>%n".formatted()
                + "  prioridade <ID> <BAIXA|NORMAL|ALTA|CRITICA>%n".formatted()
                + "  descrever <ID> --texto \"descrição completa atualizada\"%n".formatted()
                + "  ajuda%n%n".formatted()
                + "Prioridades: BAIXA, NORMAL, ALTA, CRITICA. O status inicial é ABERTO.%n".formatted()
                + "Os dados ficam em ~/.chamados-ti/chamados.dat; use -Dchamados.arquivo=/caminho para alterar.%n".formatted();
    }

    private enum SetObrigatoria {
        REGISTRAR(List.of("titulo", "descricao", "solicitante", "prioridade")),
        FILTROS(List.of("status", "prioridade", "termo"));
        private final List<String> permitidas;
        SetObrigatoria(List<String> permitidas) { this.permitidas = permitidas; }
    }
}
