package org.example.userservice.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.example.userservice.clients.KafkaProducerClient;
import org.example.userservice.dtos.EmailDto;
import org.example.userservice.exception.UserAlreadyExistException;
import org.example.userservice.exception.UserNotFoundException;
import org.example.userservice.exception.WrongPasswordException;
import org.example.userservice.model.Role;
import org.example.userservice.model.Session;
import org.example.userservice.model.User;
import org.example.userservice.repository.SessionRepository;
import org.example.userservice.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class AuthService {

    private UserRepository userRepository;
    private BCryptPasswordEncoder bCryptPasswordEncoder;
//    SecretKey key = Jwts.SIG.HS256.key().build();
    private SecretKey key = Keys.hmacShaKeyFor(
            "Thisishowinproductionwesetonekeyanditisenvironmentvariable"
                    .getBytes(StandardCharsets.UTF_8));
    private SessionRepository sessionRepository;
    private KafkaProducerClient kafkaProducerClient;
    private ObjectMapper objectMapper;

    public AuthService(UserRepository userRepository,BCryptPasswordEncoder bCryptPasswordEncoder,SessionRepository sessionRepository,KafkaProducerClient kafkaProducerClient, ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.bCryptPasswordEncoder = bCryptPasswordEncoder;
        this.sessionRepository = sessionRepository;
        this.kafkaProducerClient = kafkaProducerClient;
        this.objectMapper = objectMapper;
    }

    public boolean  signUp(String email, String password) throws UserAlreadyExistException {
        if(userRepository.findByEmail(email).isPresent()){
            throw new UserAlreadyExistException("User with email"+email+"already exists");
        }
        User user = new User();
        user.setEmail(email);
        user.setPassword(bCryptPasswordEncoder.encode(password));
        userRepository.save(user);

        //send message to kafka for a welcome mail
        try {
            EmailDto emailDto = new EmailDto();
            emailDto.setTo(email);
            emailDto.setFrom("no-reply@test.com");
            emailDto.setSubject("Welcome to Phonepay");
            emailDto.setBody("Have a pleasant payment experience");
            kafkaProducerClient.sendMessage("user_signedIn", objectMapper.writeValueAsString(emailDto));
        }catch(JsonProcessingException exception){
            throw new RuntimeException(exception.getMessage());
        }
        return true;
    }

    public String login(String email, String password) throws UserNotFoundException, WrongPasswordException {
        Optional<User> userOptional = userRepository.findByEmail(email);

        if (userOptional.isEmpty()) {
            throw new UserNotFoundException("User with email"+email+"not found");
        }
        boolean matches = bCryptPasswordEncoder.matches(
                password,
                userOptional.get().getPassword());

        if(matches){
            String token = createJwtToken(userOptional.get().getId(),new ArrayList<>(),userOptional.get().getEmail());
            Session session =  new Session();
            session.setToken(token);
            session.setUser(userOptional.get());

            Calendar calendar = Calendar.getInstance();
            Date currentDate = calendar.getTime();

            calendar.add(Calendar.DAY_OF_MONTH, 30);
            Date datePlus30Days = calendar.getTime();

            session.setExpiringAt(datePlus30Days);
            sessionRepository.save(session);
            return token;
        }else {
            throw new WrongPasswordException("wrong password");
        }
    }

    public String createJwtToken(Long userId,List<Role> roles,String email){
        Map<String, Object> dataInJwt = new HashMap<>();
        dataInJwt.put("userId",userId);
        dataInJwt.put("roles",roles);
        dataInJwt.put("email",email);

        Calendar calendar = Calendar.getInstance();
        Date currentDate = calendar.getTime();

        calendar.add(Calendar.DAY_OF_MONTH, 30);
        Date datePlus30Days = calendar.getTime();

        String token = Jwts.builder()
                .claims(dataInJwt)
                .expiration(datePlus30Days)
                .issuedAt(new Date())
                .signWith(key)
                .compact();
        return token;
    }

    public boolean validate(String token){
        try{
            Jws<Claims> claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token);
            Date expiryAt = claims.getPayload().getExpiration();
            Long userId = claims.getPayload().get("userId", Long.class);
        }catch(Exception e){
            return false;
        }
        return true;

    }
}
