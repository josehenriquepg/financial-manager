import { money } from './ledger';

test('apresenta centavos em reais', () => {
  expect(money(123456)).toMatch(/R\$\s*1.234,56/);
});
