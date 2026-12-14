import {fireEvent,render,screen,waitFor} from '@testing-library/react';
import Profile from './Profile';

test('configura apenas a conta ativa, limpa o campo e permite remover a chave',async()=>{
  const original=global.fetch;
  const mock=jest.fn(async (_url:string,options:RequestInit)=>({
    ok:true,json:async()=>({configurada:options.method==='PUT'})
  }));
  global.fetch=mock as unknown as typeof fetch;
  const confirm=jest.spyOn(window,'confirm').mockReturnValue(true);
  try{
    render(<Profile user={{id:2,nome:'Teste',email:'teste@example.org'}} busy={false} setBusy={jest.fn()}/>);
    await screen.findByText('Sem chave configurada');
    const input=screen.getByLabelText('Chave do Gemini');
    expect(input).toHaveAttribute('type','password');
    fireEvent.change(input,{target:{value:'credencial-ficticia-de-teste'}});
    fireEvent.click(screen.getByText('Salvar chave'));
    await screen.findByText('Chave configurada');
    expect(input).toHaveValue('');
    expect(mock.mock.calls[1][0]).toBe('/api/me/gemini');
    expect(Object.keys(JSON.parse(String(mock.mock.calls[1][1].body)))).toEqual(['chave']);
    fireEvent.click(screen.getByText('Remover chave'));
    await waitFor(()=>expect(screen.getByText('Sem chave configurada')).toBeVisible());
    expect(mock.mock.calls[2][1].method).toBe('DELETE');
  }finally{global.fetch=original;confirm.mockRestore();}
});
