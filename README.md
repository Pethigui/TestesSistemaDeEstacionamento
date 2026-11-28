# Sistema de Controle de Estacionamento — suíte de testes A3

## Escopo
A suíte contém os **28 identificadores CT001–CT028** previstos no documento. Os CT001–CT010 estão na classe ServicoEstacionamentoTest e os CT011–CT028 foram adicionados em na classe CasosComplementaresTest, sem duplicar os identificadores existentes.

## Organização
- `ServicoEstacionamentoTest.java`: CT001–CT010.
- `CasosComplementaresTest.java`: CT011–CT028.

Os casos foram escritos de acordo com os resultados esperados do planejamento. Quando o comportamento implementado diverge da especificação, a expectativa do teste foi mantida para evidenciar a não conformidade — não foi ajustada para coincidir com o código.

## Limitações identificadas na versão atual
- **CT027 e CT028** estão anotados com `@Disabled`: o projeto não oferece, nesta versão, API/serviço de geração de relatórios nem consulta de auditoria/eventos. Permanecem identificados como bloqueados/não implementados, e não como aprovados.
- **CT025** verifica o conflito de reservas para a mesma vaga. Os fluxos de consumo/cancelamento de reserva não possuem operações correspondentes expostas pelo serviço atual e, portanto, não são exercitados nesta versão.
- Há expectativas que provavelmente revelarão divergências no código atual, entre elas os limites de tarifa e teto diário (CT011/CT013), rejeição de pagamento acima do devido e validação de conteúdo da chave idempotente (CT014/CT015), além da expiração da janela de saída (CT018). Isso é planejamento/teste automatizado; não constitui resultado de execução.

## Como executar
Na pasta `EntregaA3/estacionamento`, com JDK 17 e Maven instalados:

```bash
mvn clean test
```

Os relatórios JUnit/Surefire serão gerados em `target/surefire-reports/`.

## Situação da execução
**Os testes foram executados**. A execução do comando mvn clean test compilou o projeto com sucesso, mas apresentou falhas durante os testes automatizados. Dos 28 testes contabilizados, 18 foram aprovados, 7 apresentaram falhas, 1 apresentou erro e 2 foram ignorados. Os principais problemas envolveram cálculo de tarifas, validação de pagamentos, controle de vagas e normalização de placas. O resultado final foi BUILD FAILURE, indicando a necessidade de correções no sistema antes de uma nova execução.
