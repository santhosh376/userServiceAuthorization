package org.example.userservice.controllers;

import org.example.userservice.dtos.*;
import org.example.userservice.exception.UserAlreadyExistException;
import org.example.userservice.exception.UserNotFoundException;
import org.example.userservice.exception.WrongPasswordException;
import org.example.userservice.services.AuthService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@Controller
@RestController
@RequestMapping("/auth")
public class AuthController {

    private AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }


    @PostMapping("/sign_up")
    public ResponseEntity<SignUpResponseDto> signUp(@RequestBody SignUpRequestDto request)  {
        SignUpResponseDto response = new SignUpResponseDto();
        try{
            if (authService.signUp(request.getEmail(), request.getPassword())) {
                response.setRequestStatus(RequestStatus.SUCCESS);
            } else {
                response.setRequestStatus(RequestStatus.FAILURE);
            }
            return new ResponseEntity<>(response, HttpStatus.OK);
        }catch(Exception e){
            response.setRequestStatus(RequestStatus.FAILURE);
            return new ResponseEntity<>(response, HttpStatus.CONFLICT);
        }
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDto> login(@RequestBody  LoginRequestDto request) {

        try {
            String token = authService.login(
                    request.getEmail(),
                    request.getPassword()
            );

            LoginResponseDto loginDto = new LoginResponseDto();
            loginDto.setRequestStatus(RequestStatus.SUCCESS);

            HttpHeaders headers = new HttpHeaders();
            headers.add("AUTH_TOKEN", token);
            return ResponseEntity
                    .status(HttpStatus.OK)
                    .headers(headers)
                    .body(loginDto);
        } catch (Exception e) {
            LoginResponseDto loginDto = new LoginResponseDto();
            loginDto.setRequestStatus(RequestStatus.FAILURE);

            HttpHeaders headers = new HttpHeaders();
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
//                    .headers(null)
                    .body(loginDto);
        }
    }

    @GetMapping("/validate")
    public boolean validate(@RequestParam("token") String token){
        System.out.println("Here I am");
        return authService.validate(token);
    }
}







    //    @PostMapping("/login")
//    public ResponseEntity<LoginResponseDto> login(LoginRequestDto request){
//        String token = authService.login(request.getEmail(), request.getPassword());
//        LoginResponseDto loginDto = new LoginResponseDto();
//        loginDto.setRequestStatus(RequestStatus.SUCCESS);
//        MultiValueMap<String, String> headers = new LinkedMultiValueMap<>();
//        headers.add("AUTH_TOKEN", token);
//        ResponseEntity<LoginResponseDto> response = new ResponseEntity<>(
//                loginDto,headers, HttpStatus.OK
//        );
//        return response;



