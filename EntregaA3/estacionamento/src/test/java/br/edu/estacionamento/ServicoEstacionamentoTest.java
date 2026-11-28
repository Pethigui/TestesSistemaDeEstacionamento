package br.edu.estacionamento;

import br.edu.estacionamento.dominio.*;
import br.edu.estacionamento.repositorio.BancoEmMemoria;
import br.edu.estacionamento.servico.CalculadoraTarifa;
import br.edu.estacionamento.servico.ServicoEstacionamento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Primeira etapa da suíte revisada: CT001 a CT010.
 * Cada cenário começa com banco em memória isolado e relógio controlado.
 */
class ServicoEstacionamentoTest {
    private BancoEmMemoria banco;
    private ServicoEstacionamento servico;
    private final ZoneId zona = ZoneId.of("America/Sao_Paulo");
    private final ZonedDateTime inicio =
            ZonedDateTime.of(2026, 9, 20, 9, 0, 0, 0, zona);

    private BigDecimal bd(String valor) {
        return new BigDecimal(valor);
    }

    private void cadastrarVaga(String codigo, TipoVaga tipo) {
        servico.cadastrarVaga(codigo, tipo);
    }

    private Ticket entrada(String placa, TipoVeiculo tipo) {
        return servico.registrarEntrada(placa, tipo);
    }

    @BeforeEach
    void prepararCenario() {
        banco = new BancoEmMemoria();
        servico = new ServicoEstacionamento(
                banco, Clock.fixed(inicio.toInstant(), zona));
    }

    @Test
    @DisplayName("CT001 - Registrar entrada válida com vaga compatível")
    void CT001_entradaValidaComVagaCompativel() {
        cadastrarVaga("C01", TipoVaga.CARRO);

        Ticket ticket = entrada("ABC1D23", TipoVeiculo.CARRO);

        assertAll(
                () -> assertNotNull(ticket),
                () -> assertEquals("ABC1D23", ticket.placa()),
                () -> assertEquals("C01", ticket.codigoVaga()),
                () -> assertEquals(EstadoTicket.ABERTO, ticket.estado()),
                () -> assertEquals(EstadoVaga.OCUPADA, banco.vagas.get("C01").estado())
        );
    }

    @Test
    @DisplayName("CT002 - Rejeitar placa em formato inválido")
    void CT002_rejeitarPlacaInvalida() {
        cadastrarVaga("C01", TipoVaga.CARRO);

        assertThrows(IllegalArgumentException.class,
                () -> entrada("ABC-1234", TipoVeiculo.CARRO));
        assertEquals(EstadoVaga.LIVRE, banco.vagas.get("C01").estado());
        assertTrue(banco.tickets.isEmpty());
    }

    @Test
    @DisplayName("CT003 - Normalizar placa minúscula antes de validar e registrar")
    void CT003_normalizarPlacaMinuscula() {
        cadastrarVaga("C01", TipoVaga.CARRO);

        Ticket ticket = entrada("abc1d23", TipoVeiculo.CARRO);

        assertEquals("ABC1D23", ticket.placa());
        assertEquals(EstadoVaga.OCUPADA, banco.vagas.get("C01").estado());
    }

    @Test
    @DisplayName("CT004 - Impedir segundo ticket ativo para a mesma placa")
    void CT004_impedirTicketAtivoDuplicado() {
        cadastrarVaga("C01", TipoVaga.CARRO);
        cadastrarVaga("C02", TipoVaga.CARRO);
        entrada("ABC1D23", TipoVeiculo.CARRO);

        assertThrows(IllegalStateException.class,
                () -> entrada("ABC1D23", TipoVeiculo.CARRO));
        assertEquals(1, banco.tickets.size());
    }

    @Test
    @DisplayName("CT005 - Rejeitar alocação em vaga incompatível com o veículo")
    void CT005_rejeitarVagaIncompativel() {
        cadastrarVaga("M01", TipoVaga.MOTO);

        assertThrows(IllegalStateException.class,
                () -> entrada("ABC1D23", TipoVeiculo.CARRO));
        assertEquals(EstadoVaga.LIVRE, banco.vagas.get("M01").estado());
        assertTrue(banco.tickets.isEmpty());
    }

    @Test
    @DisplayName("CT006 - Cadastrar vaga válida com estado inicial LIVRE")
    void CT006_cadastrarVagaValida() {
        cadastrarVaga("C10", TipoVaga.CARRO);

        Vaga vaga = banco.vagas.get("C10");
        assertNotNull(vaga);
        assertEquals("C10", vaga.codigo());
        assertEquals(TipoVaga.CARRO, vaga.tipo());
        assertEquals(EstadoVaga.LIVRE, vaga.estado());
    }

    @Test
    @DisplayName("CT007 - Rejeitar cadastro duplicado ou inválido de vaga")
    void CT007_rejeitarVagaDuplicadaOuInvalida() {
        cadastrarVaga("C10", TipoVaga.CARRO);

        assertThrows(IllegalStateException.class,
                () -> cadastrarVaga("C10", TipoVaga.CARRO));
        assertThrows(IllegalArgumentException.class,
                () -> cadastrarVaga("   ", TipoVaga.CARRO));
        assertEquals(1, banco.vagas.size());
    }

    @Test
    @DisplayName("CT008 - Vaga bloqueada não pode receber veículo")
    void CT008_bloquearVagaEImpedirAlocacao() {
        cadastrarVaga("C01", TipoVaga.CARRO);
        servico.bloquearVaga("C01");

        assertEquals(EstadoVaga.BLOQUEADA, banco.vagas.get("C01").estado());
        assertThrows(IllegalStateException.class,
                () -> entrada("ABC1D23", TipoVeiculo.CARRO));
        assertEquals(EstadoVaga.BLOQUEADA, banco.vagas.get("C01").estado());
        assertTrue(banco.tickets.isEmpty());
    }

    @Test
    @DisplayName("CT009 - Desbloquear vaga e restaurar estado LIVRE")
    void CT009_desbloquearVaga() {
        cadastrarVaga("C01", TipoVaga.CARRO);
        servico.bloquearVaga("C01");

        servico.desbloquearVaga("C01");

        assertEquals(EstadoVaga.LIVRE, banco.vagas.get("C01").estado());
    }

    @Test
    @DisplayName("CT010 - Permanência de 14min59s permanece dentro da tolerância gratuita")
    void CT010_tarifaAbaixoDaTolerancia() {
        BigDecimal valor = new CalculadoraTarifa().calcular(
                inicio, inicio.plusMinutes(14).plusSeconds(59), false);

        assertEquals(bd("0.00"), valor);
    }
}
