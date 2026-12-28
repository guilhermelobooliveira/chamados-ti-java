package br.com.guilherme.chamados;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.text.Normalizer;

/** Registro imutável de um chamado de suporte. */
public record Chamado(
        String id,
        String titulo,
        String descricao,
        String solicitante,
        Prioridade prioridade,
        Status status,
        Instant criadoEm,
        Instant atualizadoEm) {

    public enum Prioridade {
        BAIXA, NORMAL, ALTA, CRITICA;

        public static Prioridade parse(String valor) {
            return parseEnum(valor, Prioridade.class, "prioridade", "BAIXA, NORMAL, ALTA, CRITICA");
        }
    }

    public enum Status {
        ABERTO, EM_ANDAMENTO, AGUARDANDO, RESOLVIDO, FECHADO;

        public static Status parse(String valor) {
            return parseEnum(valor, Status.class, "status", "ABERTO, EM_ANDAMENTO, AGUARDANDO, RESOLVIDO, FECHADO");
        }
    }

    public Chamado {
        id = exigirTexto(id, "id", 64);
        titulo = exigirTexto(titulo, "título", 120);
        descricao = exigirTexto(descricao, "descrição", 4_000);
        solicitante = exigirTexto(solicitante, "solicitante", 100);
        Objects.requireNonNull(prioridade, "prioridade é obrigatória");
        Objects.requireNonNull(status, "status é obrigatório");
        Objects.requireNonNull(criadoEm, "data de criação é obrigatória");
        Objects.requireNonNull(atualizadoEm, "data de atualização é obrigatória");
        if (atualizadoEm.isBefore(criadoEm)) {
            throw new IllegalArgumentException("a atualização não pode ser anterior à criação");
        }
    }

    public static Chamado novo(String titulo, String descricao, String solicitante, Prioridade prioridade) {
        Instant agora = Instant.now();
        return new Chamado(UUID.randomUUID().toString(), titulo, descricao, solicitante,
                prioridade, Status.ABERTO, agora, agora);
    }

    public Chamado comStatus(Status novoStatus) {
        return new Chamado(id, titulo, descricao, solicitante, prioridade,
                Objects.requireNonNull(novoStatus), criadoEm, Instant.now());
    }

    public Chamado comPrioridade(Prioridade novaPrioridade) {
        return new Chamado(id, titulo, descricao, solicitante,
                Objects.requireNonNull(novaPrioridade), status, criadoEm, Instant.now());
    }

    public Chamado comDescricao(String novaDescricao) {
        return new Chamado(id, titulo, novaDescricao, solicitante, prioridade, status, criadoEm, Instant.now());
    }

    static String exigirTexto(String valor, String campo, int limite) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(campo + " não pode ficar vazio");
        }
        String limpo = valor.strip();
        if (limpo.length() > limite) {
            throw new IllegalArgumentException(campo + " excede o limite de " + limite + " caracteres");
        }
        return limpo;
    }

    private static <E extends Enum<E>> E parseEnum(String valor, Class<E> tipo, String campo, String opcoes) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(campo + " obrigatório. Opções: " + opcoes);
        }
        String semAcentos = Normalizer.normalize(valor.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        String normalizado = semAcentos.toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        try {
            return Enum.valueOf(tipo, normalizado);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(campo + " inválido: " + valor + ". Opções: " + opcoes);
        }
    }
}
