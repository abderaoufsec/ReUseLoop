<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Admin area - ReUseLoop</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
    <jsp:include page="/WEB-INF/views/common/header.jsp"/>
<main><h1>Administrator area</h1>
    <p>
        Signed in as
        <strong><c:out value="${sessionScope.authUser.fullName}"/></strong>
        (<c:out value="${sessionScope.authUser.role.label}"/>).
    </p>

    <h2>Operational summary</h2>
    <ul><li>Users: <c:out value="${summary.users}"/></li><li>Resources: <c:out value="${summary.items}"/></li><li>Active reservations: <c:out value="${summary.activeReservations}"/></li><li>Completed exchanges: <c:out value="${summary.exchanges}"/></li></ul>
    <h2>User administration</h2><form method="get"><label>Search <input name="q" value="<c:out value='${q}'/>"></label><button type="submit">Search</button></form>
    <table><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th>Action</th></tr><c:forEach items="${users}" var="account"><tr><td><c:out value="${account.fullName}"/></td><td><c:out value="${account.email}"/></td><td><c:out value="${account.role.label}"/></td><td><c:out value="${account.status.databaseValue}"/></td><td><form method="post" action="${pageContext.request.contextPath}/admin/users/update"><input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}"><input type="hidden" name="id" value="${account.id}"><select name="role"><option value="student" ${account.role.databaseValue eq 'student' ? 'selected' : ''}>Student</option><option value="department_staff" ${account.role.databaseValue eq 'department_staff' ? 'selected' : ''}>Staff</option><option value="admin" ${account.role.databaseValue eq 'admin' ? 'selected' : ''}>Admin</option></select><select name="status"><option value="active" ${account.status.databaseValue eq 'active' ? 'selected' : ''}>Active</option><option value="suspended" ${account.status.databaseValue eq 'suspended' ? 'selected' : ''}>Suspended</option></select><button type="submit">Save</button></form></td></tr></c:forEach></table>

    <p><a class="btn secondary" href="${pageContext.request.contextPath}/staff/resources">Manage resources</a></p>
</main><jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>
