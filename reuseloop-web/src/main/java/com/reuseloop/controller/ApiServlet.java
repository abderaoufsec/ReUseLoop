package com.reuseloop.controller;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import com.reuseloop.dao.ResourceCriteria;
import com.reuseloop.model.User;
import com.reuseloop.model.Claim;
import com.reuseloop.model.Reservation;
import com.reuseloop.model.ExchangeHistory;
import com.reuseloop.service.ReservationService;
import com.reuseloop.service.ResourceNotFoundException;
import com.reuseloop.service.ResourceService;
import com.reuseloop.util.AuthSession;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Session-authenticated read API. Browser clients send the normal HttpOnly
 * session cookie; the API deliberately exposes no mutating endpoints, so all
 * state changes remain on the existing CSRF-protected HTML routes.
 */
@WebServlet("/api/*")
public final class ApiServlet extends HttpServlet {
    private static final Gson JSON = new GsonBuilder()
            .registerTypeAdapter(Instant.class, (JsonSerializer<Instant>)
                    (value, type, context) -> new JsonPrimitive(value.toString()))
            .create();
    private transient volatile ResourceService resources;
    private transient volatile ReservationService reservations;
    @Override protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        User user=AuthSession.currentUser(request).orElse(null);
        if(user==null){write(response,401,Map.of("error",Map.of("code","unauthenticated","message","Sign in is required.")));return;}
        String path=request.getPathInfo();
        try {
            if("/resources".equals(path)){ int offset=number(request.getParameter("offset"),0,0,10_000);int limit=number(request.getParameter("limit"),20,1,100); var page=resourceService().listResources(new ResourceCriteria(request.getParameter("q"),null,null,null,null,null,offset,limit),user); write(response,200,Map.of("items",page.items(),"total",page.total(),"offset",page.offset(),"limit",page.limit())); return; }
            if(path!=null&&path.matches("/resources/[0-9]+")){long id=Long.parseLong(path.substring(11));write(response,200,resourceService().getResource(id,user));return;}
            if("/categories".equals(path)){write(response,200,Map.of("items",resourceService().findAllCategories()));return;}
            if("/claims".equals(path)){write(response,200,Map.of("items",reservationService().listMyClaims(user).stream().map(ApiServlet::claim).toList()));return;}
            if("/reservations".equals(path)){write(response,200,Map.of("items",reservationService().listMyReservations(user).stream().map(ApiServlet::reservation).toList()));return;}
            if("/exchanges".equals(path)){write(response,200,Map.of("items",reservationService().listMyExchanges(user).stream().map(ApiServlet::exchange).toList()));return;}
            write(response,404,Map.of("error",Map.of("code","not_found","message","Endpoint not found.")));
        } catch (ResourceNotFoundException e) { write(response,404,Map.of("error",Map.of("code","not_found","message",e.getMessage()))); }
          catch (IllegalArgumentException e) { write(response,400,Map.of("error",Map.of("code","invalid_request","message","Invalid request."))); }
          catch (RuntimeException e) { write(response,500,Map.of("error",Map.of("code","server_error","message","The request could not be completed."))); }
    }
    @Override protected void doPost(HttpServletRequest r,HttpServletResponse p)throws IOException{write(p,405,Map.of("error",Map.of("code","method_not_allowed","message","This API is read-only.")));}
    private ResourceService resourceService(){ResourceService s=resources;if(s==null){s=ResourceService.createDefault();resources=s;}return s;}
    private ReservationService reservationService(){ReservationService s=reservations;if(s==null){s=ReservationService.createDefault();reservations=s;}return s;}
    private static int number(String value,int fallback,int min,int max){if(value==null||value.isBlank())return fallback;int n=Integer.parseInt(value);if(n<min||n>max)throw new IllegalArgumentException();return n;}
    private static void write(HttpServletResponse response,int status,Object body)throws IOException{response.setStatus(status);response.setContentType("application/json;charset=UTF-8");JSON.toJson(body,response.getWriter());}
    private static Map<String,Object> claim(Claim value) { Map<String,Object> out=new LinkedHashMap<>(); out.put("id",value.id());out.put("itemId",value.itemId());out.put("status",value.status().databaseValue());out.put("message",value.message());out.put("createdAt",value.createdAt());out.put("decidedAt",value.decidedAt());out.put("itemTitle",value.itemTitle());return out; }
    private static Map<String,Object> reservation(Reservation value) { Map<String,Object> out=new LinkedHashMap<>(); out.put("id",value.id());out.put("itemId",value.itemId());out.put("claimId",value.claimId());out.put("status",value.status().databaseValue());out.put("expiresAt",value.expiresAt());out.put("createdAt",value.createdAt());out.put("itemTitle",value.itemTitle());out.put("pickupCodeSet",value.pickupCodeHash()!=null);out.put("pickupCodeExpiresAt",value.pickupCodeExpiresAt());return out; }
    private static Map<String,Object> exchange(ExchangeHistory value) { Map<String,Object> out=new LinkedHashMap<>();out.put("id",value.id());out.put("itemId",value.itemId());out.put("reservationId",value.reservationId());out.put("type",value.exchangeType());out.put("pickupCodeVerified",value.pickupCodeVerified());out.put("exchangedAt",value.exchangedAt());out.put("itemTitle",value.itemTitle());return out; }
}
