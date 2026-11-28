package com.reuseloop.controller;
import java.io.IOException;
import com.reuseloop.service.AdminService;
import com.reuseloop.util.*;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
@WebServlet("/admin/users/update")
public final class AdminUserServlet extends HttpServlet {
 private transient volatile AdminService service;
 @Override protected void doPost(HttpServletRequest r,HttpServletResponse p)throws IOException {if(!CsrfToken.isValid(r)){p.sendError(403);return;}try{get().updateUser(Long.parseLong(r.getParameter("id")),r.getParameter("role"),r.getParameter("status"),AuthSession.currentUser(r).orElseThrow());p.sendRedirect(r.getContextPath()+"/admin/dashboard?updated=1");}catch(RuntimeException e){p.sendError(400);}}
 private AdminService get(){AdminService s=service;if(s==null){s=AdminService.createDefault();service=s;}return s;}
}
