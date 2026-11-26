window.leftBarLinks = [];
window.leftSearchObj = {};
leftSearchObj.LeftRootNode = { ID: 0, Name: "" + ZLang("根节点") + "", Children: [], TreeId: "leftSearchNav" }
window.treeObj = null;
window.uizoom=(top.UserInfo&& top.UserInfo.Zoom)||1;//页面缩放比例
window.activeBarIdx=window.top.leftNavIndex?window.top.leftNavIndex:0;
window.sysTypeIsMoZi = window.top.SysConfig && window.top.SysConfig.SystemType == 3 ? true : false;//判断系统类型
window.sysTypeIsHY = window.top.SysConfig && (window.top.SysConfig.ProductVersion == "99204" || window.top.SysConfig.ProductVersion == "99205" || window.top.SysConfig.ProductVersion == "99206" || window.top.SysConfig.ProductVersion == "99207") ? true : false;//判断系统类型
window.hideMyNav = window.top.SysConfig && window.top.SysConfig.SystemType == 4 ? true : false;//隐藏我的导航
window.isUpdateMyMune = true;
var UserId = window.top.UserInfo.Id;
var homeinfo = window.top.PageInitParams && window.top.PageInitParams[0];
var isNewTag = homeinfo.PageShowType == "tag" ? true : false;
isNewTag ? window.open = window.parent.open : "";
if (homeinfo) {
    leftBarLinks = homeinfo.LeftLinkBars;
    window.mynavtype = homeinfo.IsShowMyMenu;
    window.IsHideStandLeftMenu = homeinfo.IsHideStandLeftMenu;
};
var tabBrhei = window.IsHideStandLeftMenu ? 10 : 52;//导航顶部切换高度与css高度保持一致;

window.getNavStorage = function () {
    if (window.localStorage) {
        return localStorage.getItem(UserId+"_navInfo");
    }
}



window.__CacheNodeIds = null;
window.GetCacheNodeIds = function ()
{
    if (window.__CacheNodeIds != null) { return window.__CacheNodeIds;  }
    var navinfoobj = top.GetNavCacheInfoObject();
    window.__CacheNodeIds = (navinfoobj.NodeId || "").split("|");
    return window.__CacheNodeIds;
}

window.isCacheMyNav = function ()
{
    var navinfoobj = top.GetNavCacheInfoObject();
    return navinfoobj.NavType == 1;
}

//创建左侧导航html
window.createNavHtml=function(){
  var t=sysTypeIsMoZi,dat="";
  var navHtml=creatLeftNavHtml();
    dat = "", tab = "";
    var ishidembar = t || window.IsHideStandLeftMenu;
 
    //顶部选项卡按钮
    tab = "<div class='navTitle' id=\"navTitle\" ishidestand='" + window.IsHideStandLeftMenu + "' style='display:" + (ishidembar ? "none" : "") + "'>" +
        "    <ul>" +
        "      <li id=menugd1 class=\"standardNav\">" +
        "        <span class=\"nmbar actived\" id='nmd1' onclick='goBackStaNav();updateStorageByTab(0)'" + (hideMyNav ? "style='width:100%'" : "") + " home-data-step='1'>" + (hideMyNav ? ZLang("标准导航"): ZLang("标准"))+ "</span>"+
                (hideMyNav ? "" : "<span home-data-step='2' class=\"nmbar\" id='nmd2' onclick='showMyComNav();updateStorageByTab(1)' >" + ZLang("我的") + "</span>") +
        "      </li>" +
        "      <li id=menugd2 class=\"myNav\">" +
       // "        <span class='serchpancont'><input class=navsearch type='text' placeholder='" + ZLang('搜索导航') +"''><img src='../skin/default/images/leftNav/sear-gray.png' class=navsearimg /></span>" +
        "      </li>" +
        "    </ul>" +
        "  </div>";

  //导航
  dat += "  <div id=\"leftMuneNav\">"
  dat += tab
  dat += "    <div id=\"leftMune\">"
  dat+=   "      <ul class=\"leftmune\">"+ navHtml.leftNav1 +"</ul>";
  dat+= "    </div>"
  var version = "";
  try { version = window.top.document.getElementsByName("version")[0].getAttribute("content"); } catch (e) { }
  dat += t ? "    <div id=\"verisonNum\"><span title=\""+ZLang("点击查看版本详情")+"\" id=\"verlinkbox\" onclick=\"top.window.ShowAutoMeDlg()\">" + version.slice(1, version.length) + "</span></div>" : 
          "<div id='commUsed' title='"+ZLang("常用")+"' onclick='showMyComNav()'><div class='nav_icon'><img src='../skin/default/images/leftNav/cused.png'></div><h1>"+ZLang("常用")+"</h1></div>";
  dat += "    <div id=\"muneMainNav\">"
  dat += "       <div class='menuPanel menuPanel1'>" + navHtml.leftNav2 + "</div>"
  dat+=   "    </div>"
  dat+=   "  </div>"
  dat+=   "  <div class=\"munePage\">"+(t?"":creatCommNav())+"</div>";
  return dat;
}

//生成左侧一级(html)和二级导航(html2)的html;
function creatLeftNavHtml() {
    window.NetChildHomePages[ZLang("看板")] = ""
    if (!leftBarLinks || !leftBarLinks.length) {return { leftNav1: "", leftNav2: "" } }
    var html = [],html2 = [];
    var isswich = false
    var activeBarIdx1 = window.GetCacheNodeIds()[0];
    for (var i = 0; i < leftBarLinks.length; i++) {
        if (activeBarIdx1 == leftBarLinks[i].ID) {
            isswich = true
            break
        }
    }
  for (var i = 0; i < leftBarLinks.length; i++) {
    var nav1 = leftBarLinks[i];
    var tit = nav1.Title;
    var childs = nav1.ChildMenus;
    if ((sysTypeIsMoZi && tit == ""+ZLang("账号")+""||tit == ""+ZLang("参数设置")+"" || tit == ""+ZLang("更多")+"") && !nav1.Parentid) {continue;}    
      if (tit == ZLang("看板") && childs.length>0) {
          window.NetChildHomePages[ZLang("看板")] = "../../"+childs[0].Url
      }
      html.push(creatLeftNavLiBar(nav1,i,isswich))//创建一级导航html
    html2.push(creatLeftNavLiItem(childs, i))//创建二级导航html
    }
    
    var topBar = "<div class='foldNav' id='leftNavFoldIcon' " + (sysTypeIsMoZi ? " onclick='pickup(this)' title='"+ZLang("收起左侧导航")+"'" : " onclick='pickUpNav(this)' title='"+ZLang("收起左侧导航")+"'") + ">" + getNavBarTitleHtm() +
                "<div id='foldBorder'></div>"+
                "<div class='fold'>"+
                  "<span class='foldIcon'></span>"+
                "</div>"+
        "</div> <div class='serchpancont'><input class=navsearch type='text' placeholder='" + ZLang('搜索') + "''><img src='../../SYSA/skin/default/images/leftNav/sear-gray.png' class=navsearimg /></div><div class='navsear-dialog' id='treeNav' style='height:" + ($('body').outerHeight() - 43) + "px'><div class='no-icon'></div><div class='no-msg'>" + ZLang('无数据信息') + "</div></div><div class='navmark'></div><div id='expandIcon' onclick='expandNav()' title='" + ZLang("展开左侧导航") + "'><span class='iisfo'></span></div>"
        //"<div id='expandIcon' onclick='expandNav()' title='" + ZLang("展开左侧导航") + "'><img src='../skin/default/images/leftNav/shink.png'></div>"
    var pwin = window.parent;
    var doc = pwin ? pwin.document : "";
    var isExpandom = doc.getElementById("expandIcon");
    if (!isExpandom) {
        bodyPartHTML().append(topBar)
    }
   
   // topBar +
    html2 = html2.join("")
  return {leftNav1:html.join(""),leftNav2:html2}
}

//左侧一级导航bar
function creatLeftNavLiBar(obj,idx, isswich){//v,id,i,icon;
    if (!isswich && idx == 0) {
        var cacheinfo = top.GetNavCacheInfoObject();
        cacheinfo.SetMenuNode(obj.ID + "");
        cacheinfo.Save();
        window.__CacheNodeIds = null
    }
    var str = '', cname;
    var activeBarIdx1 = window.GetCacheNodeIds()[0];
    cname = activeBarIdx1 == obj.ID ? "navActived" : (!activeBarIdx1 && idx == 0 ? "navActived" : "");
    if (cname && (obj.Title == ""+ZLang("设置")+"" || obj.Title == ""+ZLang("回收站")+"")) {
        var mleftbody = window.parent.document.getElementById("mleftbody");
        var expandIcon = window.parent.document.getElementById("expandIcon");
        changeLeftMenuWidth(mleftbody, 92)
        $(expandIcon).addClass("none");
    }
    str = "<li  id='bar_" + obj.ID + "' data-index='0_" + idx + "' ids-data=" + obj.ID +" class='" + cname +"'>"
    if (sysTypeIsMoZi) {
        str +=
            "<div class='nav_icon icon" + idx + "'>" +
            "<img class='" + (idx == activeBarIdx ? "hiddenImg" : "") + "' src='../skin/default/images/MoZihometop/leftNav/" + (obj.Ico ? obj.Ico : "01.png") + "'>" +
            "<img class='" + (idx == activeBarIdx ? "" : "hiddenImg") + "' src='../skin/default/images/MoZihometop/leftNav/" + (obj.Ico ? obj.Ico.replace("0", "") : "1.png") + "'>" +
            "</div>"
    } else {
        str += "<div class='nav_icon'>" +
            "<img class='white' src='../skin/default/images/leftNav/" + (obj.Ico ? obj.Ico : "01.png") + "'>" +
            "<img class='black' src='../skin/default/images/leftNav/" + (obj.Ico ? (obj.Ico.replace(".png","") + "_s.png") : "01_s.png") + "'>" +
            "</div>"
    }
  str +=    "<h1>" + (obj.Title || "") + "</h1>"+
          "</li>";
  return str; 
}

//左侧二级导航
function creatLeftNavLiItem(childs,idx){
  var isTJ=idx&&leftBarLinks[idx].Title==""+ZLang("统计")+""?true:false;//统计做特殊处理
  var isProduce=idx&&leftBarLinks[idx].Title==""+ZLang("生产")+""?true:false;//是否是生产模块
    var isSys = idx && leftBarLinks[idx].Title == "" + ZLang("系统") + "" ? true : false;//是否是系统模块
    var isZj = idx && leftBarLinks[idx].Title == "" + ZLang("质检") + "" ? true : false;//是否是生产模块
    var iskb = idx && leftBarLinks[idx].Title == ZLang("看板") ? true : false;//一体化的智能看板
  var cname =  " hidden";
  var parentID = childs[0] && childs[0].ParentID;
  var cacheids = window.GetCacheNodeIds();
  var activeBarIdx1 = cacheids[0];
  var activeBarIdx2 = cacheids[1];
  if (activeBarIdx1 && activeBarIdx1 == parentID) { cname = "" } else if (!activeBarIdx1 && idx == 0) {cname ="" } ;
  var str="<ul class='muneMainNav" + cname + "'>";
  for(var j=0;j<childs.length;j++){
      var child = childs[j];
      var title = (child.Title || "");
      var id = child.ID;
    //  var cname2 = activeBarIdx2 && activeBarIdx2 == id ? " listActived" : "";
      var cname2 = "";
      title = window.top.SysConfig.Lang == 'zh_cn' && !window.sysTypeIsMoZi && title.length > 5 ? (title.slice(0, 4) + "<br>" + title.slice(4, title.length)) : title
      var issbgl = isProduce && title == ""+ZLang("设备管理")+"" ? true : false;//设备管理特殊处理
      var ishysz = window.sysTypeIsHY && isSys && title == "" + ZLang("启用设置") + "" ? true : false;//启用设置
      var ishyhsz = window.sysTypeIsHY && isSys && title == "" + ZLang("回收站") + "" ? true : false;//回收站
      var isscgzt = window.sysTypeIsHY && isProduce && title == "" + ZLang("生产工作台") + "" ? true : false;//生产工作台
      var isscda = window.sysTypeIsHY && isProduce && title == "" + ZLang("生产档案") + "" ? true : false;//生产档案
      var isgcjm = window.sysTypeIsHY && isProduce && title == "" + ZLang("工厂建模") + "" ? true : false;//工厂建模
      var iscpzs = window.sysTypeIsHY && isZj && title == "" + ZLang("产品追溯") + "" ? true : false;//产品追溯
      if (window.top.SysConfig.ProductVersion == "99214" || window.top.SysConfig.ProductVersion == "99215") {
          if (isSys && title == "" + ZLang("启用设置") + "") { ishysz = true; }
          if (isSys && title == "" + ZLang("回收站") + "") { ishyhsz = true; }
          if (isProduce && title == "" + ZLang("生产工作台") + "") { isscgzt = true; }
          if (window.top.SysConfig.ProductVersion == "99215" && isZj && title == "" + ZLang("产品溯源") + "") { iscpzs = true; }
      }
      var event
      if (isTJ) {
          event = "onclick='scrollToColumn(this)'"
      } else if (issbgl){
          event = "onclick='window.open(\"../../" + child.Url +"\",\"MOM\",\"openNewTag=1,width=1200,height=660,left=100,top=100\")'"
      } else if (ishysz || ishyhsz || isscgzt || isscda || iscpzs || isgcjm ) {
          cname2 +="nochild"
          event = "onclick='window.top.execMenuByNodeAttr(null,\"" + child.OPenMode + "\",\"" + child.Url + "\")'"
      } else if (iskb && child.Url) {
          cname2 += "nochild"
          event = "onclick='window.top.execMenuByNodeAttr(null,\"" + child.OPenMode + "\",\"" + child.Url + "\")'"
      } else {
          event = "onclick='updatePanel(this)'"
      }
      str += "<li id='bar_" + id + "' data-index='0_" + idx + "-1_" + j + "' ids-data=" + (parentID + "|" + id) + " class='" + cname2 + "' " + event + ">" +
            "<h1>" + title +(sysTypeIsMoZi ? "<div class='arrow_icon_div'><span class='arrow_icon'></span></div>":"")+
            "</h1>"+
           "</li>";    
  }
  str+="</ul>";
  return str
}

//获取二级导航顶部标题
function getNavBarTitleHtm(){
  if(!window.sysTypeIsMoZi){
      return "<span id='showNavTitleBar'>" + "" + "</span>"
  }else{
    return  "<span id='showNavTitleBar'>" + leftBarLinks[activeBarIdx].Title + "</span>"
  }
}

//常用导航创建
function creatCommNav(){
    //此句暂时注释以防后面加回来，下面部分注释同理
    var str = /*"<div id='commUsedNavBar'><span class='barTitle'>"+ZLang("常用导航")+"</span><span class='setIcon' onclick='window.open(\"./myNavSetting.html\",\"setMyTree\",\"height=800,width=1200,left=50,top=30,z-look=yes,status=no,toolbar=no,menubar=no,location=no,resizable=yes,scrollbars=yes\")'></span></div>" +*/
        "<div id='commUsedNavTree'></div>" +
        "<div id='goBackNav' onclick='window.open(\"./myNavSetting.html?ver=3213\",\"setMyTree\",\"height=800,width=1200,left=50,top=30,z-look=yes,status=no,toolbar=no,menubar=no,location=no,resizable=yes,scrollbars=yes\")'><span class='gobacktext'>"+ZLang("设置导航")+"</span></div>";
    return str;
}

var isFirstDefOpenCache = true;
function isFirstDefOpen()
{
    if (window.IsDefShowMyNav != 1) { return false; }
    if (isFirstDefOpenCache) { isFirstDefOpenCache = false; return true; }
    return false;
}
function updateMyComNav() {
    if ($("#nmd2").hasClass('actived')) {
        isUpdateMyMune = true
        showMyComNav()
    } else {
        isUpdateMyMune = true
    }
}

//我的常用导航
function showMyComNav() {
    if (window.sysTypeIsMoZi) { return ""; }
    var mleftbody = window.parent.document.getElementById("mleftbody");
    var expandIcon = window.parent.document.getElementById("expandIcon");
    changeLeftMenuWidth(mleftbody, 212)
    $(expandIcon).hide();
   
    bodyPartHTML().find('.navsear-dialog').hide()
    bodyPartHTML().find('.navmark').hide()
   /* bodyPartHTML().find('.serchpancont').hide()*/
    bodyPartHTML().find('.navsearch').val('')
    bodyPartHTML().find('.foldNav').hide()
    window.treeObj ? "" : "";
    !isUpdateMyMune?"":(
    $.ajax({
        type: 'get',
        dataType: 'text',
        url: "../../SYSN/json/comm/MyMenuApi.ashx?actionName=ReloadMyMenu",
       /* beforeSend: function () {
            $("#commUsedNavTree").html("<div class='getInfoTips'><div class='onRunTime'></div>"+ZLang("数据正在加载中")+"...</div>")
        },*/
        success: function (res) {
            if (res) {
                window.treeObj = eval("(" + res + ")");
            }
            var html = []; 
            window.currSelNavNodeNavHtmlIds = "";
            html.push("<div class='myNavTree'>"+ creatTreeHtml() +"</div>")
            $("#commUsedNavTree").html(html.join(""));
            isUpdateMyMune = false;
        },
        error: function (e) {
            console.log(e);
        },
        complete: function (r) {

        }
    }))
    var hei = mleftbody.offsetHeight - tabBrhei;
    $("#navContain .munePage").css({ "top": tabBrhei +"px", "height": hei+"px","display":"block" });
    //window.top.ExecuteNewGuide("commUsedGuide")
    $("#nmd1").removeClass("actived");
    $("#nmd2").addClass("actived");
   
}

function setNavLeftExpand() {
    if (!window.treeObj || window.treeObj.length == 0) { return; }
    var navinf = top.GetNavCacheInfoObject();
    treepos = (navinf.MyNodeIds || "");
    if (!treepos || treepos.indexOf("|") == -1) { window.treeObj[0].Open = true; return; }
    var pos = treepos.split("|");
    var exck = false;
    for (var i = 0; i < window.treeObj.length; i++) {
        var tnode = window.treeObj[i];
        if (tnode.ID == pos[0])
        {
            tnode.Open = true;
            exck = true;
        }
        if (tnode.ID == pos[1]) { window.currSelNavNodeNavHtmlIds = tnode.ID }
    }
    if (!exck) { window.treeObj[0].Open = 1; } 
}

function goBackStaNav() {
    $("#navContain .munePage").css({ "display": "none" });
    var mleftbody = window.parent.document.getElementById("mleftbody");
    var leftMuneActived = $("#leftMune li.navActived h1").html();
    if (leftMuneActived == "" + ZLang("设置") + "" || leftMuneActived == "" + ZLang("回收站") + "") {
        changeLeftMenuWidth(mleftbody, 92)
        bodyPartHTML().find('.foldNav').hide()
        bodyPartHTML().find('.serchpancont').hide()
      //  bodyPartHTML().find('.serchpancont').hide()
        bodyPartHTML().find('#expandIcon').show()
    } else {
        changeLeftMenuWidth(mleftbody, 212)
        bodyPartHTML().find('.foldNav').show()
        bodyPartHTML().find('#expandIcon').hide()
        bodyPartHTML().find('.serchpancont').show()
    }
    $("#nmd1").addClass("actived");
    $("#nmd2").removeClass("actived");
    bodyPartHTML().find('.navsear-dialog').hide()
    bodyPartHTML().find('.navmark').hide()
    bodyPartHTML().find('.navsearch').val('')
}

 function creatTreeHtml(){
  var str=window.treeObj;
  if(!str||!str.length){
      return "<div class='noInfo'></div><span class='navInfo'>"+ZLang("没有内容～")+"</span><a class='add' onclick='window.open(\"./myNavSetting.html\",\"setMyTree\",\"height=800,width=1200,left=50,top=30,z-look=yes,status=no,toolbar=no,menubar=no,location=no,resizable=yes,scrollbars=yes\")' href='javascript:void(0);'>"+ZLang("去设置")+"</a>"
  }else{
      var event1 = "onclick='toggleNavList(this)'";
      var btnGroup = { count: 2, classTxt: ["toggleBtn", "delBtn"], txt: ['', '<span class=delItemA onclick=delClcikItem(this)>' + ZLang("删除") +'</span>'],event: [event1] };
      var root = { ID: 0, Name: ""+ZLang("根节点")+"", Children: [], Open: false,TreeId: "leftmySearchNav" };
      return drawTree(str, root , { btnGroup: btnGroup, open: false });
  }
 }

//阻止事件冒泡
function stopPop(e) {
    var e = e || window.event;
    e.stopPropagation ? e.stopPropagation() : window.event.cancelBubble = true;
}

function resetleftnav(){
  var w=window.screen.width;
  var h=window.screen.height;
  if(w<1390){
   $("body").addClass("screenl1400").removeClass("screenl1600");
  }else if(w<1601){
  $("body").addClass("screenl1600").removeClass("screenl1400").addClass("screenl1600");
  }
  if(h>900){ $("body").removeClass("screenl1400").removeClass("screenl1600")}
}
window.CloneObject = function (obj, deep, filter) {
    if (obj === null || typeof obj !== 'object') {
        return obj;
    }
    // 处理Array
    if (Object.prototype.toString.call(obj) === '[object Array]') {
        var copy = [];
        for (var i = 0, len = obj.length; i < len; i++) {
            copy[i] = window.CloneObject(obj[i], deep, filter);
        }
        return copy;
    }
    // 处理Object
    if (typeof obj === 'object') {
        var copy = {};
        for (var attr in obj) {
            if (obj.hasOwnProperty(attr)) {
                var shouldCopy = true;
                if (filter) {
                    if (Object.prototype.toString.call(filter) === '[object Array]') {
                        shouldCopy = (filter == attr);
                    } else if (typeof filter === 'string' && (filter == attr)){
                        shouldCopy = false
                    }
                }
                if (shouldCopy) {
                    copy[attr] = window.CloneObject(obj[attr], deep, filter);
                }
            }
        }
        return copy;
    }
    return obj;
}
var getIEVer = function () {
    var userAgent = navigator.appVersion;
    var msie = userAgent.indexOf('MSIE ');
    var trident = userAgent.indexOf('Trident/');
    if (msie > 0) {
        return parseInt(userAgent.substring(msie + 5, userAgent.indexOf('.', msie)), 10);
    } else if (trident > 0) {
        var rv = userAgent.indexOf('rv:');
        return parseInt(userAgent.substring(rv + 3, userAgent.indexOf('.', rv)), 10);
    }
    else {
        return 100;
    }
};
var leftBarLinksCopy = getIEVer() > 8 ? window.CloneObject(leftBarLinks, 2, 'parent') : leftBarLinks
/*
**@dec 信湖三级导航生成
**@param data-index:0_0-1_0-2_0,节点级数_下标-节点级数_下标
**@method updatePanel
*/
function updatePanel(a) {
  stopPop();
  updateStorageByNav(a.getAttribute("ids-data"))
  $(a).addClass("listActived").siblings().removeClass("listActived");
  var index = a.getAttribute("data-index");
  var  htm = [];
    var content = formatNavData(index, leftBarLinksCopy);//格式化json数据
  htm=creatPanelHtml(index,content)//html
  //创建面板容器
    window.parent.creatMunePanel($(a).offset(), htm, $(a));
}

//格式化末级导航数据
function formatNavData(index,leftBarLinks){
  var m = index.split("-");
  var idx1 = m[0].split("_")[1];
  var idx2 = m[1].split("_")[1];
    var secondItem = leftBarLinks[idx1]["ChildMenus"][idx2];
  var content = secondItem.ChildMenus;
  if(sysTypeIsMoZi){creatComHandle(content);}//常用操作
  var obj = {},
        arr = [];
  for (var i = 0; i < content.length; i++) {
      if (content[i].ChildMenus.length === 0 && !!content[i].Url) {
          arr.push(content.splice(i, 1)[0]);
          i--;
        }
    }
    if (arr.length > 0) {        
        obj.Title = secondItem.Title;
        obj.Open = secondItem.Open;
        obj.ChildMenus = arr;
        content.unshift(obj);
 }
  return content
}

//末级导航面板html生成
function creatPanelHtml(index,childs){
  var html=[]
  var content=childs,index3,idx0,createFanTree;
  for (var j = 0; j < content.length; j++) {
    var t = content[j]
    title = "<h1 style='*display:inline;" + (sysTypeIsMoZi ? "font-family:\""+ZLang("微软雅黑")+"\";font-size:14px;" : "") + "'>" +t.Title + "</h1>";
    listContent = "";
    index3 = index+"-2_" + j;
    if (!t.ChildMenus || !t.ChildMenus.length) {continue;}
    for (var i = 0; i < t.ChildMenus.length; i++) {
      var thirdNav = t.ChildMenus[i];
      if (!thirdNav.Title) {continue;}
      idx0 = index3 + "-3_" + i;
      listContent += "<a title='"+thirdNav.Title+"' style='" + (sysTypeIsMoZi ? "font-family:\""+ZLang("微软雅黑")+"\";font-size:14px;" : "") + "' id='" + thirdNav.ID + "'  data-index='" + idx0 + "' class='bills' " + eventAndOpenMode(thirdNav) + ">" + thirdNav.Title + "</a>";
    }
    html.push("<div>");
    html.push(title);
    html.push("<div class='billList' style='" + (sysTypeIsMoZi ? "margin-bottom:10px;" : "") + "'>" + listContent + "</div>");
    html.push("</div>");
  }
  return html;
}


function eventAndOpenMode(obj) {
    return " onclick='" + (sysTypeIsMoZi ? ";countNum(this," + obj.ClickNum + ");" : "")
            + "window.top.execMenuByNodeAttr(null,\"" + obj.OPenMode + "\",\"" + obj.Url + "\")' "
            + " href='javascript:void(0);' ";
} 

//updatePanel 结束

//信湖一级导航图标切换
function changeNavIcon(dom){
  var imgs = $(dom).siblings().find("div.nav_icon img");
  var t;
  for (var i = 0; i < imgs.length; i++) {
    var img = imgs[i];
    t = $(img).attr("class").indexOf("hiddenImg") >= 0;
    if (i % 2 == 0 && t) {
      $(img).removeClass("hiddenImg")
    } else if (i % 2 > 0 && !t) {
      $(img).addClass("hiddenImg")
    }
  }
  var activeImgs = $(dom).find("div.nav_icon img");
  activeImgs.eq(0).addClass("hiddenImg");
  activeImgs.eq(1).removeClass("hiddenImg");
}

//net二级页面
window.NetChildHomePages = {};
window.NetChildHomePages[ZLang("统计")] = "../../SYSN/view/Statistics/default.ashx?MenuIndex=1";
window.NetChildHomePages[ZLang("生产")] = "../../SYSN/view/childhome/childhome.html?key=%u751f%u4ea7";
window.NetChildHomePages[ZLang("研发")] = "../../SYSN/view/childhome/childhome.html?key=%u7814%u53d1";
window.NetChildHomePages["GMP"] = "../../SYSN/view/init/homes/newmain.ashx";
window.NetChildHomePages["GSP"] = "../../SYSN/view/init/homes/newmain.ashx";

//处理二级导航title,以及右侧子框架内的首页页面
function changeBarHome(text) {
   
    !sysTypeIsMoZi || bodyPartHTML().find("#showNavTitleBar").html(text);
    var url = window.NetChildHomePages[text];
    bodyPartHTML().find("#leftNavFoldIcon").show()
    if (!url) {
        url = text == "" + ZLang("账号") + "" ? "javascript:void(0);" : ("childhome.asp?key=" + escape(text));
        if (text == ZLang("设置") || text == ZLang("回收站")) {
            bodyPartHTML().find("#leftNavFoldIcon").hide()
            bodyPartHTML().find(".serchpancont").hide()
        }
    }
    bodyPartHTML().find("#showNavTitleBar").parent()[0].href = url;
    sysTypeIsMoZi || setTab(text);
}

//切换右侧子导航首页（zb）
function setTab(txt){
  if(parent.frames["mainFrame"]){
      var key = txt.replace(/\n/g,"").replace(/\r/g,"");
    var nemekey = (","+ZLang("销售")+","+ZLang("营销")+","+ZLang("采购")+","+ZLang("库存")+","+ZLang("财务")+","+ZLang("办公")+","+ZLang("人资")+","+ZLang("参数设置")+",")
      nemekey += ("," + ZLang("工程") + "," + ZLang("仓储") + "," + ZLang("委外") + "," + ZLang("质检") + "," + ZLang("项目") + "," + ZLang("设计") + ",")
      nemekey += ("," + ZLang("施工") + "," + ZLang("分包") + "," + ZLang("物资") + "," + ZLang("综合") + "," + ZLang("商机") + ",")//天成
      nemekey += ("," + ZLang("质量") + ","), nemekey += ("," + ZLang("账号") + ",")
    if (nemekey.indexOf(","+key+",") >= 0){
        //加载完成以后才能做2级导航跳转
        var setMsg = top.document.getElementById("sd0003");
        if (!setMsg || setMsg.style.display != "block") {
            var url = "childhome.asp?key=" + escape(key);
            if (isNewTag) {            
                window.open(url);
            } else {
                parent.frames["mainFrame"].location.href = url;
            }
        }
	}
  }
}

/*****mz专属开始******/
//创建常用操作
function creatComHandle(c) {
  var arr = [];
  for (var i = 0; i < c.length; i++) {
    var child = c[i];
    if (child.Title == ""+ZLang("常用操作")+"") {continue;}
    child && child.ChildMenus ? arr = arr.concat(child.ChildMenus) : "";
  }
  arr.sort(compare);
  arr = arr.slice(0, 4);
  var len = arr.length;
  if (len) {
    if (arr[0] && arr[0].ClickNum < 5) {
      arr = []
    } else if (arr[0] && arr[0].ClickNum >= 5) {
        while (arr[len - 1] && arr[len - 1].ClickNum < 5 && len > 0) {
        arr = arr.splice(0, len - 1)
        len--;
      }
    }
    }
  if (c[0] && c[0].Title == ""+ZLang("常用操作")+"") {
      c[0].ChildMenus = arr 
  } else {
    var obj = {
      "Title": ""+ZLang("常用操作")+"",
      "ChildMenus": arr
    };
    c.unshift(obj);
  }
}

//数组对象排序
function compare(a, b) {
  return a.ClickNum - b.ClickNum < 0 ? 1 : -1;
}

/*****mz专属结束*****/

//统计点击左侧导航滚动到对应栏目
function scrollToColumn(a){
  $(a).addClass("listActived").siblings().removeClass("listActived");
  var text=$(a).text();
  if (window.top) {
    window.top.ViewScrollToText = text;
  }
  var mainFrame=window.parent.document.getElementById("mainFrame");
  var contentWUrl=mainFrame?mainFrame.contentWindow.location.href:"";
  if(mainFrame&&contentWUrl.indexOf("Statistics/default.ashx?MenuIndex=1")>0){
      mainFrame && mainFrame.contentWindow && mainFrame.contentWindow.ViewScrollTo ?mainFrame.contentWindow.ViewScrollTo(text):""
  }else{
      if(window.parent.HomeTabs && window.parent.HomeTabs.TabsPool) {
window.parent.HomeTabs.TabsPool.AddTab({ canIframe: false, "url": "../../SYSN/view/Statistics/default.ashx?MenuIndex=1", "psign": '', "openerTab": '', "openerWin": '' })          
      } else if (mainFrame) {
          mainFrame.src = "../../SYSN/view/Statistics/default.ashx?MenuIndex=1";
      }
    var len = $(window.parent.document.getElementById("iframesDivc")).find('iframe').length;
    
    for (var i = 0; i < len; i++) {
        var dom =  $(window.parent.document.getElementById("iframesDivc")).find('iframe').eq(i)
        if (dom[0] && dom[0].contentWindow && dom[0].contentWindow.ViewScrollTo && dom.attr('src').indexOf('Statistics/default.ashx?MenuIndex=1') > -1) {
            dom[0].contentWindow.ViewScrollTo(text)
        }
    }
  }
}

//初始化时转到活跃的导航的位置
function resetActNavPos(){
  var index = window.top.leftNavIndex;
    if (typeof index == 'number') {
        $('.leftmune>li')[index].click();
    }
}
function changeLeftMenuWidth(dom, width) {
    //防止动画导致获取的宽度不准确
      $(dom).width(width)
}

//页面初始化
window.onpageinit = function(){
    if ((top == window || (top.app && top.app.IeVer >= 100)) && uizoom != 1) {
        $("body").css({ "position": "relative", "zoom": window.uizoom })
    }

      if(window.onCommPageInit){ window.onCommPageInit(); }
    var htm = window.createNavHtml();
    if (window.IsHideStandLeftMenu) { $("#navContain").addClass("noStandLeftMenu"); }
      $("#navContain").html(htm);
      //显示标准导航/我的导航
    if (mynavtype || window.IsHideStandLeftMenu || isCacheMyNav()) {
        if (window.SysConfig && window.SysConfig.SystemType == 4) {
        } else {
            window.IsDefShowMyNav = 1; showMyComNav();
        }
    }
      $("#navContain").css("opacity","1")
      resetleftnav();
      //resetActNavPos();

  //事件绑定
  //一级导航点击事件监听;
    $(document).on("click", "#leftMune ul.leftmune li", function () {
        updateStorageByNav(this.getAttribute("ids-data"), $(this).text());
        changeBarHome($(this).text());
        window.top.hideLeftNav();
        var mleftbody = window.parent.document.getElementById("mleftbody");
        var expandIcon = window.parent.document.getElementById("expandIcon");
        changeLeftMenuWidth(mleftbody,212)
        $(expandIcon).removeClass("none").hide();
        $(this).addClass("navActived").siblings().removeClass("navActived");
        changeNavIcon(this);
        var url = "";
        var h = this && this.children[1];//ie上直接取this.innerText会出现换行符
        var nav1text = h && h.innerText || "";
        switch (nav1text) {
            case ""+ZLang("设置")+"":
                $(expandIcon).addClass("none");
                changeLeftMenuWidth(mleftbody, 92)
                url = "../../SYSA/china2/homeseting/homeSet.html";
                if (isNewTag) { window.open(url) } else {
                    var mainHome = window.parent.document.getElementById("mainFrame");
                    mainHome.src = url;
                }
                break;
            case ""+ZLang("回收站")+"":
                $(expandIcon).addClass("none");
                changeLeftMenuWidth(mleftbody, 92)
                url = "../../SYSN/view/comm/RecycleBin.ashx";
                if (isNewTag) { window.open(url) } else {
                    var mainHome = window.parent.document.getElementById("mainFrame");
                    mainHome.src = url;
                }
                return
            default:
                var url = window.NetChildHomePages[nav1text];
                if (url) {
                    $(expandIcon).removeClass("none");
                    if (isNewTag) { window.open(url) } else {
                        var mainHome = window.parent.document.getElementById("mainFrame");
                        mainHome.src = url;
                    }
                }
                goBackStaNav()
                break;   
        }
        
        var index = $(this).index();
        var ul = $("#muneMainNav ul.muneMainNav").eq(index);
        ul.children().removeClass("listActived");//删除上次选中的节点
        ul.removeClass("hidden").siblings().addClass("hidden");//展示相应的二级导航
        window.top.leftNavIndex = index;//保存当前选中的节点,框架内刷新保持节点处于选中状态
  })

  $(document).click(function () {
    var divlay = window.parent.document.getElementById("navPanelMask");
    if (!divlay) {return;}
    if (divlay.offsetHeight) {
        divlay.style.display = 'none';
    }
  });

    window.onresize = function () {//此处宽度的改变也会触发
        var hei = document.body.offsetHeight - tabBrhei;
        if (hei == window.beforeHeight) { return }
        window.beforeHeight = hei
        $("#navContain .munePage").css({ "height": hei + "px" });
    }
}
//常用导航打开关闭事件
function toggleNavList(a) {
    var p = a.parentNode;
    if (toggleExpand) { toggleExpand(p);}
}
//常用导航的点击
$(function () {
    $("#navContain").on("click", "#commUsedNavTree ul.tree_view1 a.text", function () {
        $(".myNavTree ul.tree_view1 a.text").parent().removeClass("actived");
        $(this).parent().addClass("actived");
    })
    if (!window.OnMouseOverDontTriggerClick){
        $('.muneMainNav li').hover(function () {
            //设备管理特殊处理
            var clickName = $(this).attr('onclick')
            if (clickName.indexOf('updatePanel') > -1 || clickName.indexOf('scrollToColumn') > -1) {
                var now = Date.now();
                var openMenuTime = window.top.openMenuTime||0
                if (now - openMenuTime>50) {
                        $(this)[0].click();
                    }
                }
            /*        updatePanel($(this)[0])*/
        }, function () {
            $('.muneMainNav li').removeClass("listActived");
            if (window.parent.document.getElementById('navPanelMask')) {
                window.parent.document.getElementById('navPanelMask').style.display = 'none'
            }

        })
    }
   
    if ($('.navActived').find('h1').html() == ZLang("设置") || $('.navActived').find('h1').html() ==  ZLang("回收站")) {
        bodyPartHTML().find("#leftNavFoldIcon").hide()
        bodyPartHTML().find(".serchpancont").hide()
    }
    InitLeafNodesA(window.leftBarLinks)
    for (var i = 0; i < window.leftBarLinks.length; i++) {
        InitLeafNodes(window.leftBarLinks[i],'SearchNav')
    }
    leftSearchObj.LeftRootNode.Children = window.leftBarLinks;
   
    bodyPartHTML().find(".navsearch").on("input", function (event) {
       /* var e = event || window.event || arguments.callee.caller.arguments[0];
        if (e && e.keyCode == 13) {*/
            var k = $.trim(bodyPartHTML().find('.navsearch').val());
            if (k == '') {
                bodyPartHTML().find("#treeNav").hide();
                bodyPartHTML().find(".navmark").hide()
                return;
        }
        if ($("#nmd2").hasClass('actived')) {
            leftSearchObj.LeftleafNodes = window.leafNodes_leftmySearchNav || [];//我的导航末级节点;
            leftSearchObj.LeftRootNode.Children = leftSearchObj.myTreenode||[]
            leftSearchObj.ModifyLeafNodesAttr(leftSearchObj.LeftRootNode.Children, { IsHide: true, Open:true });
            var isSearched = leftSearchObj.KeepLeafNodesDisplayByKeyWords(k, 'Name');
            isSearched ? (leftSearchObj.getStandarNavView(1), bodyPartHTML().find("#treeNav").show(), bodyPartHTML().find(".navmark").show()) : showNoMsg();
        } else if ($("#nmd1").hasClass('actived')){
            leftSearchObj.LeftleafNodes = window.leafNodes_SearchNav || [];//左侧导航末级节点;
            leftSearchObj.LeftRootNode.Children = window.leftBarLinks||[];            ;
            leftSearchObj.ModifyLeafNodesAttr(leftSearchObj.LeftRootNode.Children, { IsHide: true });
            if (window.IsProjectSystem) {
                var isSearched = leftSearchObj.KeepLeafNodesDisplayByKeyWords(k, "Name");
            } else {
                var isSearched = leftSearchObj.KeepLeafNodesDisplayByKeyWords(k);
            }
            isSearched ? (leftSearchObj.getStandarNavView(), bodyPartHTML().find("#treeNav").show(), bodyPartHTML().find(".navmark").show()) : showNoMsg();
        }
        //}
    });

    bodyPartHTML().find('.navmark').on('click', function () {
        window.parent.clearBox()
    })

})
//更新左侧导航
function updateStorageByTab(n)
{
    var cacheinfo = top.GetNavCacheInfoObject();
    cacheinfo.SetNavType(n,1);
    cacheinfo.Save(); 
}

function updateStorageByNav(n,text) {
    var cacheinfo = top.GetNavCacheInfoObject();
    if (mynavtype) {
        cacheinfo.SetMenuNode("");
        cacheinfo.Save();
        return;
    }
    cacheinfo.SetMenuNode(n,text);
    cacheinfo.Save();
}
//绘制树开始
function drawTree(data, node1, set) {
    var node = node1 || rootNode;
    formatStdData(data, node, "", false);
    setNavLeftExpand();
    leftSearchObj.myTreenode = node.Children;
    var treeNodes = node.Children;
    var html = [];
    var set = intSetting(set);
    creatTreeHtmls(treeNodes, html, set);
    return "<div class='my_nav_tree_view'>" + html.join("") + "</div>";
}
function InitLeafNodesA(arr) {
    for (var i = 0; i < arr.length; i++) {
        arr[i].Name = arr[i].Title;
        arr[i].Children = arr[i].ChildMenus;
        arr[i].index = i
        arr[i].Open = true;
        InitLeafNodesA(arr[i].ChildMenus);
    }
}
//修改树节点属性
leftSearchObj.ModifyLeafNodesAttr = function (datas, attr) {
    for (var i = 0; i < datas.length; i++) {
        var data = datas[i];
        for (n in attr) {
            data[n] = attr[n]
        }
        if (data.Children) {
            leftSearchObj.ModifyLeafNodesAttr(data.Children, attr)
        }
    }
}

leftSearchObj.KeepLeafNodesDisplayByKeyWords =function (k,name) {
    var flag = false;
    var IsNavLeftActivedReset = true;
    if (!name) { name = "Title" }
    for (var i = 0; i < leftSearchObj.LeftleafNodes.length; i++) {
        var node = leftSearchObj.LeftleafNodes[i];
        if (node[name].indexOf(k) >= 0) {
            node.IsHide = false;
            if (!flag) { flag = node; }
            var nd = node.parent;
            while (nd && nd.ID) {
                nd.IsHide = false;
                nd = nd.parent;
                if (IsNavLeftActivedReset && nd && nd.Level == 0 && (nd.index * 1) == window.navLeftActived) { IsNavLeftActivedReset = false }
            }
        }
    }
    if (IsNavLeftActivedReset && flag) {
        var pflag = flag.parent;
        while (pflag) {
            if (pflag.Level == 0) {
                window.navLeftActived = pflag.index * 1;
                break
            }
            pflag = pflag.parent;
        }
    }
    return flag;
}

leftSearchObj.getStandarNavView = function (bool) {
   
    var leftNav = leftSearchObj.creatLeftNav(bool);
    bodyPartHTML().find("#treeNav").html(leftNav.navTree || "");

}
leftSearchObj.creatLeftNav = function (bool) {
   // if (!window.DataSource.MenuSourceList || !window.DataSource.MenuSourceList.length) { return }
    var html1 = [], html2 = [];
    var MenuSourceList = leftSearchObj.LeftRootNode.Children;
    for (var i = 0; i < MenuSourceList.length; i++) {
        var menu = MenuSourceList[i];
        menu.index = i;
        html1.push(this.creatLeftNavHtm(menu, i));
        html2.push(this.creatTreeNav(menu, i,bool));
    }
    return { navBar: html1.join(""), navTree: html2.join("") };
}
leftSearchObj.creatLeftNavHtm = function (obj, idx) {
    return ""
}
leftSearchObj.creatTreeNav = function (obj, idx,bool) {
    var html = []
    html.push("<div class='menuPanel'>");
    if (bool) { data = [obj]; } else { data = obj.Children; }
    
    creatTreeHtmls(data, html, { openStyle: 1, open: true, btnGroup: { count: 1, classTxt: ["add_btn"], event: ["onclick='add(this)'"] } });
    html.push("</div>");
    return html.join("");
}

function showNoMsg() {
    bodyPartHTML().find("#treeNav").show()
    bodyPartHTML().find('.navsear-dialog').html("<div class='no-icon'></div><div class='no-msg'>" + ZLang('无数据信息') + "</div>")
}

function bodyPartHTML() {
    var pwin = window.parent;
    var doc = pwin ? pwin.document : "";
    return $(doc.body);
}

function delClcikItem(dom) {
    var ids = $(dom).parent().attr('id').split('btn1_1_')[1];
    $.ajax({
        type: 'get',
        dataType: 'json',
        url: "../../SYSN/json/comm/MyMenuApi.ashx?actionName=DelMyMenu&ids=" + ids,
        success: function (res) {
            updateMyComNav()
        }
    })
}
