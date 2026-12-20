package com.campus.rollrun.net;

/** 登录响应 UserInfo（最小必需集 + 常用资料字段；其余 Gson 自动忽略）。 */
public final class UserInfo {
    public String token;
    public int uid;
    public int unid;
    public String username;
    public String psw;
    public String nickname;
    public String name;
    public String icon;
    public boolean bIcon;
    public String campusId;
    public String campusName;
    public boolean registed;
    public boolean infoComplete;
    public int sex;
    public float weight;
    public String role;
    public String roleName;
    public String depart;
    public int departmentId;
    public String grade;
    public String gradeClass;
    public int classId;
    public String enrollmentYear;
    public String email;
    public String birthday;
    public String alias;
    public boolean bindingQQ;
    public boolean bindingWechat;
    public int completeType;
}
