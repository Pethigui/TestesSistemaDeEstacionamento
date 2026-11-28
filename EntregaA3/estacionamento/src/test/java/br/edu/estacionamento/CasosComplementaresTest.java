package br.edu.estacionamento;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import br.edu.estacionamento.dominio.EstadoTicket;
import br.edu.estacionamento.dominio.EstadoVaga;
import br.edu.estacionamento.dominio.Pagamento;
import br.edu.estacionamento.dominio.Reserva;
import br.edu.estacionamento.dominio.Ticket;
import br.edu.estacionamento.dominio.TipoVaga;
import br.edu.estacionamento.dominio.TipoVeiculo;
import br.edu.estacionamento.repositorio.BancoEmMemoria;
import br.edu.estacionamento.servico.CalculadoraTarifa;
import br.edu.estacionamento.servico.ServicoEstacionamento;

/** Casos complementares CT011 a CT028, derivados do planejamento revisado. */
class CasosComplementaresTest {
    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final ZonedDateTime INICIO = ZonedDateTime.of(2026, 9, 20, 9, 0, 0, 0, ZONA);
    private BancoEmMemoria banco;
    private RelogioControlavel relogio;
    private ServicoEstacionamento servico;

    private static BigDecimal bd(String valor) { return new BigDecimal(valor); }

    @BeforeEach
    void preparar() {
        banco = new BancoEmMemoria();
        relogio = new RelogioControlavel(INICIO.toInstant(), ZONA);
        servico = new ServicoEstacionamento(banco, relogio);
    }

    private void vagaCarro() { servico.cadastrarVaga("C01", TipoVaga.CARRO); }
    private Ticket entradaCarro(String placa) { return servico.registrarEntrada(placa, TipoVeiculo.CARRO); }
    private Ticket ticketPago() {
        vagaCarro();
        Ticket t = entradaCarro("ABC1D23");
        relogio.avancar(Duration.ofMinutes(16));
        BigDecimal devido = servico.calcular(t.id());
        servico.pagar(t.id(), devido, "DINHEIRO", "CHAVE-" + t.id());
        return t;
    }

    @Test
    @DisplayName("CT011 - Tarifa exatamente no limite de tolerância: R$ 0,00")
    void CT011_tarifaNoLimiteDeTolerancia() {
        BigDecimal valor = new CalculadoraTarifa().calcular(INICIO, INICIO.plusMinutes(15), false);
        assertEquals(bd("0.00"), valor);
    }

    @Test
    @DisplayName("CT012 - Tarifa imediatamente após tolerância: R$ 8,00")
    void CT012_tarifaAposTolerancia() {
        BigDecimal valor = new CalculadoraTarifa().calcular(INICIO, INICIO.plusMinutes(15).plusSeconds(1), false);
        assertEquals(bd("8.00"), valor);
    }

    @Test
    @DisplayName("CT013 - Fração de hora e teto diário")
    void CT013_fracaoDeHoraETetoDiario() {
        CalculadoraTarifa calculadora = new CalculadoraTarifa();
        assertEquals(bd("13.00"), calculadora.calcular(INICIO, INICIO.plusMinutes(60).plusSeconds(1), false),
                "60min01s deve cobrar a primeira hora e uma fração adicional");
        assertEquals(bd("40.00"), calculadora.calcular(INICIO, INICIO.plusHours(24), false),
                "A cobrança deve respeitar o teto diário");
    }

    @Test
    @DisplayName("CT014 - Rejeitar pagamento inferior ou superior ao valor devido")
    void CT014_rejeitarPagamentoDivergente() {
        vagaCarro();
        Ticket t = entradaCarro("ABC1D23");
        relogio.avancar(Duration.ofMinutes(16));
        BigDecimal devido = servico.calcular(t.id());
        assertThrows(IllegalArgumentException.class,
                () -> servico.pagar(t.id(), devido.subtract(bd("0.01")), "DINHEIRO", "MENOR"));
        assertThrows(IllegalArgumentException.class,
                () -> servico.pagar(t.id(), devido.add(bd("0.01")), "DINHEIRO", "MAIOR"));
        assertEquals(EstadoTicket.ABERTO, t.estado());
        assertTrue(banco.pagamentosPorChave.isEmpty());
    }

    @Test
    @DisplayName("CT015 - Idempotência por chave e conteúdo do pagamento")
    void CT015_idempotenciaPorChaveEConteudo() {
        vagaCarro();
        Ticket t = entradaCarro("ABC1D23");
        relogio.avancar(Duration.ofMinutes(16));
        BigDecimal devido = servico.calcular(t.id());
        Pagamento primeiro = servico.pagar(t.id(), devido, "DINHEIRO", "IDEMP-1");
        Pagamento repetido = servico.pagar(t.id(), devido, "DINHEIRO", "IDEMP-1");
        assertSame(primeiro, repetido, "Repetição idêntica deve devolver o pagamento original");
        assertThrows(IllegalArgumentException.class,
                () -> servico.pagar(t.id(), devido.add(bd("1.00")), "CARTAO", "IDEMP-1"),
                "Mesma chave com conteúdo diferente deve ser rejeitada");
        assertEquals(1, banco.pagamentosPorChave.size());
    }

    @Test
    @DisplayName("CT016 - Saída dentro da janela permitida")
    void CT016_saidaDentroDaJanela() {
        Ticket t = ticketPago();
        relogio.avancar(Duration.ofMinutes(14));
        assertDoesNotThrow(() -> servico.registrarSaida(t.id()));
        assertEquals(EstadoTicket.ENCERRADO, t.estado());
        assertEquals(EstadoVaga.LIVRE, banco.vagas.get("C01").estado());
    }

    @Test
    @DisplayName("CT017 - Saída exatamente no limite de 15 minutos")
    void CT017_saidaNoLimiteDaJanela() {
        Ticket t = ticketPago();
        relogio.avancar(Duration.ofMinutes(15));
        assertDoesNotThrow(() -> servico.registrarSaida(t.id()));
        assertEquals(EstadoTicket.ENCERRADO, t.estado());
        assertEquals(EstadoVaga.LIVRE, banco.vagas.get("C01").estado());
    }

    @Test
    @DisplayName("CT018 - Saída após expiração deve exigir recálculo e não liberar vaga")
    void CT018_saidaAposExpiracaoERecalculo() {
        Ticket t = ticketPago();
        relogio.avancar(Duration.ofMinutes(15).plusSeconds(1));
        assertThrows(IllegalStateException.class, () -> servico.registrarSaida(t.id()));
        assertNotEquals(EstadoTicket.ENCERRADO, t.estado());
        assertEquals(EstadoVaga.OCUPADA, banco.vagas.get("C01").estado());
    }

    @Test
    @DisplayName("CT019 - Saída atualiza ticket e libera a vaga de forma consistente")
    void CT019_consistenciaLiberacaoVaga() {
        Ticket t = ticketPago();
        relogio.avancar(Duration.ofMinutes(5));
        servico.registrarSaida(t.id());
        assertAll(
                () -> assertEquals(EstadoTicket.ENCERRADO, t.estado()),
                () -> assertNotNull(t.saida()),
                () -> assertEquals(EstadoVaga.LIVRE, banco.vagas.get(t.codigoVaga()).estado())
        );
    }

    @Test
    @DisplayName("CT020 - Cancelar ticket elegível e rejeitar cancelamento de ticket encerrado")
    void CT020_cancelamentoEConsistencia() {
        vagaCarro();
        Ticket cancelavel = entradaCarro("ABC1D23");
        servico.cancelar(cancelavel.id());
        assertEquals(EstadoTicket.CANCELADO, cancelavel.estado());
        assertEquals(EstadoVaga.LIVRE, banco.vagas.get("C01").estado());

        Ticket encerrado = entradaCarro("DEF4G56");
        relogio.avancar(Duration.ofMinutes(16));
        servico.pagar(encerrado.id(), servico.calcular(encerrado.id()), "DINHEIRO", "PAG-020");
        servico.registrarSaida(encerrado.id());
        assertThrows(IllegalStateException.class, () -> servico.cancelar(encerrado.id()));
        assertEquals(EstadoTicket.ENCERRADO, encerrado.estado());
    }

    @Test
    @DisplayName("CT021 - Cadastrar mensalista válido")
    void CT021_cadastrarMensalistaValido() {
        servico.cadastrarMensalista("ABC1D23", INICIO.minusDays(1), INICIO.plusDays(30));
        vagaCarro();
        Ticket t = entradaCarro("ABC1D23");
        assertTrue(t.mensalista());
        assertEquals(1, banco.mensalistas.size());
    }

    @Test
    @DisplayName("CT022 - Distinguir mensalista vigente, vencido e inexistente")
    void CT022_validarMensalistaVigenteVencidoEInexistente() {
        servico.cadastrarVaga("C01", TipoVaga.CARRO);
        servico.cadastrarVaga("C02", TipoVaga.CARRO);
        servico.cadastrarVaga("C03", TipoVaga.CARRO);
        servico.cadastrarMensalista("ABC1D23", INICIO.minusDays(1), INICIO.plusDays(1));
        servico.cadastrarMensalista("DEF4G56", INICIO.minusDays(3), INICIO.minusDays(1));

        Ticket vigente = entradaCarro("ABC1D23");
        Ticket vencido = entradaCarro("DEF4G56");
        Ticket inexistente = entradaCarro("GHI7J89");
        assertAll(
                () -> assertTrue(vigente.mensalista()),
                () -> assertFalse(vencido.mensalista()),
                () -> assertFalse(inexistente.mensalista())
        );
    }

    @Test
    @DisplayName("CT023 - Criar reserva válida para vaga disponível")
    void CT023_criarReservaValida() {
        vagaCarro();
        Reserva reserva = servico.reservar("ABC1D23", "C01", INICIO.plusHours(2));
        assertNotNull(reserva.id());
        assertEquals("ABC1D23", reserva.placa());
        assertEquals("C01", reserva.vaga());
        assertEquals(INICIO.plusHours(2), reserva.chegada());
        assertEquals(EstadoVaga.RESERVADA, banco.vagas.get("C01").estado());
    }

    @Test
    @DisplayName("CT024 - Expirar reserva no limite temporal")
    void CT024_expiracaoNoLimite() {
        vagaCarro();
        Reserva reserva = servico.reservar("ABC1D23", "C01", INICIO.plusMinutes(30));
        relogio.avancar(Duration.ofMinutes(44).plusSeconds(59));
        servico.expirarReservas();
        assertFalse(reserva.expirada(), "Antes do limite a reserva deve continuar válida");
        assertEquals(EstadoVaga.RESERVADA, banco.vagas.get("C01").estado());
        relogio.avancar(Duration.ofSeconds(1));
        servico.expirarReservas();
        assertTrue(reserva.expirada(), "No instante de expiração deve expirar conforme a regra implementada");
        assertEquals(EstadoVaga.LIVRE, banco.vagas.get("C01").estado());
    }

    @Test
    @DisplayName("CT025 - Impedir reservas conflitantes para a mesma vaga")
    void CT025_conflitoDeReserva() {
        vagaCarro();
        servico.reservar("ABC1D23", "C01", INICIO.plusHours(1));
        assertThrows(IllegalStateException.class,
                () -> servico.reservar("DEF4G56", "C01", INICIO.plusHours(1).plusMinutes(5)));
        assertEquals(1, banco.reservas.size());
        assertEquals(EstadoVaga.RESERVADA, banco.vagas.get("C01").estado());
    }

    @Test
    @DisplayName("CT026 - Consultar ocupação por estado")
    void CT026_consultarOcupacaoPorEstado() {
        servico.cadastrarVaga("C01", TipoVaga.CARRO);
        servico.cadastrarVaga("C02", TipoVaga.CARRO);
        servico.cadastrarVaga("C03", TipoVaga.CARRO);
        servico.bloquearVaga("C03");
        entradaCarro("ABC1D23");
        Map<EstadoVaga, Long> ocupacao = servico.ocupacao();
        assertAll(
                () -> assertEquals(1L, ocupacao.get(EstadoVaga.LIVRE)),
                () -> assertEquals(1L, ocupacao.get(EstadoVaga.OCUPADA)),
                () -> assertEquals(1L, ocupacao.get(EstadoVaga.BLOQUEADA)),
                () -> assertEquals(0L, ocupacao.get(EstadoVaga.RESERVADA))
        );
    }

    @Test
    @Disabled("Bloqueado: a versão do projeto não disponibiliza serviço/API de geração de relatórios (RF-022 a RF-024).")
    @DisplayName("CT027 - Gerar relatório previsto na ERS")
    void CT027_gerarRelatorioPrevistoNaErs() {
        fail("Implementar quando a API de relatórios estiver disponível.");
    }

    @Test
    @Disabled("Bloqueado: a versão do projeto não disponibiliza consulta de auditoria/eventos (RF-025).")
    @DisplayName("CT028 - Auditoria e limites do período de consulta")
    void CT028_auditoriaELimitesDoPeriodo() {
        fail("Implementar quando a API de auditoria estiver disponível.");
    }

    /** Clock simples e determinístico para avançar o tempo nos testes temporais. */
    private static final class RelogioControlavel extends Clock {
        private Instant instante;
        private final ZoneId zona;
        private RelogioControlavel(Instant instante, ZoneId zona) { this.instante = instante; this.zona = zona; }
        void avancar(Duration duracao) { instante = instante.plus(duracao); }
        @Override public ZoneId getZone() { return zona; }
        @Override public Clock withZone(ZoneId zone) { return new RelogioControlavel(instante, zone); }
        @Override public Instant instant() { return instante; }
    }
}
