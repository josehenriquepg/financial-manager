package br.com.financeiro.controller;

import java.time.DateTimeException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 *
 * @author josé henrique
 */
@RestControllerAdvice
class ErrosFinanceiros {
    @ExceptionHandler({IllegalArgumentException.class,ArithmeticException.class})
    ProblemDetail validar(RuntimeException e){
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
            e instanceof ArithmeticException?"Valor fora do intervalo permitido.":"Confira os dados enviados.");
    }
    @ExceptionHandler({HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            DateTimeException.class, NumberFormatException.class})
    ProblemDetail entradaInvalida(){
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Confira os dados enviados.");
    }

    @ExceptionHandler(DataAccessException.class)
    ProblemDetail persistencia(){
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,"Não foi possível concluir a operação.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail vinculo(){
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,"Dados inválidos ou referência indisponível. Atualize a página.");
    }
}
