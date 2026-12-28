package br.com.guilherme.chamados;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

/** Persistência binária local, com arquivo temporário atômico e bloqueio entre processos. */
public final class ChamadoStore {
    private static final int MAGIC = 0x43485449; // CHTI
    private static final int VERSAO = 1;
    private static final int LIMITE_CHAMADOS = 100_000;
    private final Path arquivo;
    private final Path diretorio;
    private final Path arquivoLock;

    public ChamadoStore(Path arquivo) {
        this.arquivo = arquivo.toAbsolutePath().normalize();
        this.diretorio = this.arquivo.getParent();
        if (diretorio == null) throw new IllegalArgumentException("o caminho do arquivo precisa ter um diretório");
        this.arquivoLock = diretorio.resolve(this.arquivo.getFileName() + ".lock");
    }

    public Path caminhoArquivo() { return arquivo; }

    public List<Chamado> listar() throws IOException {
        return comBloqueio(this::ler);
    }

    public Chamado registrar(Chamado chamado) throws IOException {
        return comBloqueio(() -> {
            List<Chamado> todos = ler();
            if (todos.size() >= LIMITE_CHAMADOS) throw new IOException("limite local de chamados atingido");
            todos.add(chamado);
            gravar(todos);
            return chamado;
        });
    }

    public Chamado alterar(String id, UnaryOperator<Chamado> alteracao) throws IOException {
        return comBloqueio(() -> {
            List<Chamado> todos = ler();
            for (int i = 0; i < todos.size(); i++) {
                Chamado atual = todos.get(i);
                if (atual.id().equals(id)) {
                    Chamado atualizado = alteracao.apply(atual);
                    if (!atualizado.id().equals(id)) throw new IOException("a alteração não pode mudar o identificador");
                    todos.set(i, atualizado);
                    gravar(todos);
                    return atualizado;
                }
            }
            throw new IllegalArgumentException("chamado não encontrado: " + id);
        });
    }

    private <T> T comBloqueio(IoSupplier<T> acao) throws IOException {
        rejeitarLink(diretorio, "diretório de dados");
        Files.createDirectories(diretorio);
        rejeitarLink(diretorio, "diretório de dados");
        protegerDiretorio(diretorio);
        rejeitarLink(arquivo, "arquivo de dados");
        rejeitarLink(arquivoLock, "arquivo de bloqueio");
        try (FileChannel canal = FileChannel.open(arquivoLock, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            protegerArquivo(arquivoLock);
            try (FileLock ignorado = canal.lock()) {
                rejeitarLink(arquivo, "arquivo de dados");
                return acao.get();
            }
        }
    }

    private List<Chamado> ler() throws IOException {
        if (!Files.exists(arquivo, LinkOption.NOFOLLOW_LINKS)) return new ArrayList<>();
        rejeitarLink(arquivo, "arquivo de dados");
        if (Files.size(arquivo) > 64L * 1024 * 1024) throw new IOException("arquivo de dados excede 64 MiB");
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(arquivo)))) {
            if (in.readInt() != MAGIC) throw new IOException("arquivo de dados inválido (assinatura)");
            int versao = in.readInt();
            if (versao != VERSAO) throw new IOException("versão de dados não suportada: " + versao);
            int quantidade = in.readInt();
            if (quantidade < 0 || quantidade > LIMITE_CHAMADOS) throw new IOException("quantidade de registros inválida");
            List<Chamado> lista = new ArrayList<>(quantidade);
            for (int i = 0; i < quantidade; i++) {
                try {
                    lista.add(new Chamado(in.readUTF(), in.readUTF(), in.readUTF(), in.readUTF(),
                            Chamado.Prioridade.valueOf(in.readUTF()), Chamado.Status.valueOf(in.readUTF()),
                            Instant.parse(in.readUTF()), Instant.parse(in.readUTF())));
                } catch (IllegalArgumentException | EOFException e) {
                    throw new IOException("registro inválido ou incompleto no arquivo de dados", e);
                }
            }
            if (in.read() != -1) throw new IOException("dados extras após o último registro");
            return lista;
        } catch (EOFException e) {
            throw new IOException("arquivo de dados truncado", e);
        }
    }

    private void gravar(List<Chamado> lista) throws IOException {
        Path temporario = Files.createTempFile(diretorio, ".chamados-", ".tmp");
        try {
            protegerArquivo(temporario);
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporario)))) {
                out.writeInt(MAGIC);
                out.writeInt(VERSAO);
                out.writeInt(lista.size());
                for (Chamado c : lista) {
                    out.writeUTF(c.id());
                    out.writeUTF(c.titulo());
                    out.writeUTF(c.descricao());
                    out.writeUTF(c.solicitante());
                    out.writeUTF(c.prioridade().name());
                    out.writeUTF(c.status().name());
                    out.writeUTF(c.criadoEm().toString());
                    out.writeUTF(c.atualizadoEm().toString());
                }
            }
            try {
                Files.move(temporario, arquivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporario, arquivo, StandardCopyOption.REPLACE_EXISTING);
            }
            protegerArquivo(arquivo);
        } finally {
            Files.deleteIfExists(temporario);
        }
    }

    private static void rejeitarLink(Path caminho, String tipo) throws IOException {
        if (Files.isSymbolicLink(caminho)) throw new IOException(tipo + " não pode ser link simbólico");
    }

    private static void protegerDiretorio(Path caminho) throws IOException {
        try {
            Files.setPosixFilePermissions(caminho, Set.of(PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        } catch (UnsupportedOperationException ignored) {
            // Em sistemas sem permissões POSIX, as ACLs do usuário do sistema operacional se aplicam.
        }
    }

    private static void protegerArquivo(Path caminho) throws IOException {
        try {
            Files.setPosixFilePermissions(caminho, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException ignored) {
            // Em sistemas sem permissões POSIX, as ACLs do usuário do sistema operacional se aplicam.
        }
    }

    private interface IoSupplier<T> { T get() throws IOException; }
}
