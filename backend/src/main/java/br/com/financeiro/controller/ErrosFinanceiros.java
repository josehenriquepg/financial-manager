package br.com.financeiro.controller;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
class ErrosFinanceiros {
    @ExceptionHandler({IllegalArgumentException.class,ArithmeticException.class})
    ProblemDetail validar(RuntimeException e){
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
            e instanceof ArithmeticException?"Valor fora do intervalo permitido.":e.getMessage());
    }
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    ProblemDetail vinculo(){
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,"Dados inválidos ou referência indisponível. Atualize a página.");
    }
}
