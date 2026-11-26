window.my_navSeting={};
window.DataSource = {};
window.defaultSelect = undefined;
window.saveMuneListCheck=true;
window.navLeftActived=0;
my_navSeting.LeftRootNode = { ID: 0, Name: ""+ZLang("根节点")+"", Children: [], TreeId:"leftNav"}
my_navSeting.MenuRootNode = { ID: 0, Name: ""+ZLang("根节点")+"", Children: [], TreeId: "rightView" }
my_navSeting.MiddleRows=[];
my_navSeting.TreeMap = {};
my_navSeting.isFromTemplate = 0;
window.top.isNavSetingPage = 1;//进入子页面
window.soleMuneSign = 0;

my_navSeting.creatNavAndTree = function () {
 window.DataSource.IsShowMyMenu ? (document.getElementById("defaultNav").checked = true) : "";
 if (window.DataSource.IsShowMyMenuSet != 1) { $("#nav_control").hide() }//IsShowMyMenuSet是否显示默认导航设置，显示 1，不显示 0
 formatStdData1(DataSource.MenuSourceList,my_navSeting.LeftRootNode,1, false);
 formatStdData1(DataSource.MyMenuList,my_navSeting.MenuRootNode,null,true);
  this.InitMune();
  this.getMyMenuList();
  this.getStandarNavView();
  this.getMyNavView();
  this.getMyNavModel();
  resizeWindow();
  $("div.addNavBtn").show();
  $("#treeNav").show();
  // initChooseStatus();
}
my_navSeting.InitMune = function () {
    var m = my_navSeting.MenuRootNode&&my_navSeting.MenuRootNode.Children;
    if (!m || !m.length) { return; }
    window.soleMuneSign = 0;
    for (var i = 0; i < m.length; i++) {
        m[i].MuneId = window.soleMuneSign; 
        window.soleMuneSign++;
    }
}
my_navSeting.getMyNavModel=function(){}
my_navSeting.getMyMenuList=function(){
  this.updateSelectMune();
}

my_navSeting.updateSelectMune=function(selected){//这个与上面的目录更新是一样的，需要服务端更新一下目录的名称，就可以把这个删除
    var options=my_navSeting.MenuRootNode.Children;
    opt = {}, flag = false;swich=false
  for(var i=0;i<options.length;i++){
    opt = options[i];
    opt.index = i;
    //加入只有一个下拉选项的判断
      if (defaultSelect == options[i].MuneId) {
          swich = true
      }
    isSelected = (selected == opt.MuneId || (defaultSelect == undefined && options.length == 1)) ?"selected" : "";
      if (isSelected) {
          defaultSelect = options[i].MuneId;
          flag = true
          var pid = "nav_" + options[i].ID
          my_navSeting.ChoseNode = [pid]
      }
  }
  //是否默认选中默认目录
    if (!options || !options.length) {
        defaultSelect = 0
        var pid = "nav_xnid" + (falseId+1)
        my_navSeting.ChoseNode = [pid]
    } else{
        if (defaultSelect == undefined || !swich) {
            defaultSelect = options[0].MuneId
            if (options[0].falseId) {
                var pid = "nav_xnid" + options[0].falseId
                my_navSeting.ChoseNode = [pid]
            } else {
                var pid = "nav_" + options[0].ID
                my_navSeting.ChoseNode = [pid]
            }
        }
    }
}
my_navSeting.getMyNavView=function(){
  var myNavView=my_navSeting.creatMyNav111();
  setTimeout(function(){
    $("#previewMyNavTree").html(myNavView);
  }, 20)
}
my_navSeting.getStandarNavView=function(){
  var leftNav= my_navSeting.creatLeftNav();
  $("#leftMenu").html(leftNav.navBar||"");
  $("#treeNav").html(leftNav.navTree||"");
}

my_navSeting.cacheNavTree = [] // 缓存
my_navSeting.operateMenuId = ""

my_navSeting.creatLeftNav=function(){
  if(!window.DataSource.MenuSourceList||!window.DataSource.MenuSourceList.length){return}
  var html1=[],html2=[];
  var MenuSourceList=my_navSeting.LeftRootNode.Children;
  for(var i=0;i<MenuSourceList.length;i++){
    var menu = MenuSourceList[i];
    menu.index = i;
    html1.push(this.creatLeftNavHtm(menu,i));
    html2.push(this.creatTreeNav(menu,i));
  }
  my_navSeting.cacheNavTree = html2
  my_navSeting.operateMenuId = ""
  return {navBar:html1.join(""),navTree:html2.join("")};
}

my_navSeting.creatTreeNav=function(obj,idx){
  if (my_navSeting.operateMenuId) {
    // 判断obj及其子节点中是否有my_navSeting.operateMenuId，如果没有则返回my_navSeting.cacheNavTree[idx]
    if (!my_navSeting.findNodeById(my_navSeting.operateMenuId,  obj) && obj) {
      var cacheItem = my_navSeting.cacheNavTree[idx]
      var cacheItemArr = cacheItem.split("<div class='topNav'")
      if (cacheItemArr.length > 1) {
        cacheItemArr[0] = "<div class='menuPanel "+(idx==window.navLeftActived?"":"hidden")+"'><div class='topNav'"
      }
      return cacheItemArr.join("")
    }
  }
  var html=[]
  html.push("<div class='menuPanel "+(idx==window.navLeftActived?"":"hidden")+"'>");
  html.push("<div class='topNav'>"+obj.Name+""+ZLang("功能菜单")+"</div>");
  data=obj.Children;
  creatTreeHtmls(data,html,{openStyle:1,open:true,btnGroup:{count:1,classTxt:["add_btn"],event:["onclick='add(this)'"]}});
  html.push("</div>");
  return html.join("");
}

my_navSeting.creatMyNav111=function(){
  var event1="onmouseover='viewOriName(this)' onmouseout='$(\"#originTips\").hide();'"
  var event2="onclick='changePos(this,\"up\",1)'"
  var event3="onclick='changePos(this,\"down\",1)'"
  var event4="onclick='del(this)'"
/* var btnGroup = { count: 4, classTxt: ["view", "up", "down", "del"], event: [event1, event2, event3, event4], title: ['', ZLang("上移"), ZLang("下移"), ZLang("删除")]}*/
  var btnGroup = { count: 2, classTxt: ["view", "del"], event: [event1, event4], title: ['', ZLang("删除")] }
  var html=["<div class='my_nav_tree_view'>"];
  var data=my_navSeting.MenuRootNode.Children;
  creatTreeHtmls(data,html,{isEdit:1,btnGroup:btnGroup,open:true,drag:true})
  html.push("</div>");
  //html.push("<div id='currMoveDiv' style='display:none;position:absolute'></div>")
  return html.join("");
}
my_navSeting.creatLeftNavHtm = function (obj, idx) {
    return "<li class='" + (idx == window.navLeftActived ? "navActived" : "") + "' onclick='setTab(this)' " + (obj.IsHide?"style='display:none;'":"") + ">" + obj.Name + "</li>"
}

function refreshSelect(){
  var trs=$("#add_table_body").find("tr");
  var data=my_navSeting.MiddleRows,str;
  $("#Ztl_MenuList").html(my_navSeting.updateSelectMune())
  for(var i=0;i<data.length;i++){
    str=my_navSeting.updateSelectMune(data[i].sortid);
    $(trs[i]).find("select").html(str);
    data[i].sortid=window.defaultSelect;
  }
  window.saveMuneListCheck=true;
}
/*function resetSelectBoxPos(a){
  var posL=a.offsetLeft;
    var posT = a.offsetTop + a.offsetHeight;
  var w = a.offsetWidth*1+2;
  $("#multipleModel").css({left:posL+"px",top:posT+"px",width:w+"px"})
}*/
function setTab(a){
  $(a).addClass("navActived").siblings().removeClass("navActived");
  var idx=$(a).index();
  $(".menuPanel").eq(idx).removeClass("hidden").siblings().addClass("hidden")
  window.navLeftActived=idx;
}

function add(a){
  var url=a.parentNode.getAttribute("url");
  var val=a.parentNode.getAttribute("text");
  var id = a.id;
    if ($(a).hasClass('duihao')) {
        return
    }
    $(a).addClass("duihao")
    var MenuID = 0;
    try {MenuID = id.split('_')[2]} catch (err) {}
    my_navSeting.MiddleRows.push({ sortid: defaultSelect + "", rowindex: 1, title: val, url: url, nodeId: id, orititle: val, MenuID: MenuID })
    my_navSeting.operateMenuId = MenuID
    initChooseStatus()
    addMyMenuView()
}

//超过50不允许录入
function watchValLength(a){
var val=a.value
  if(val>50){
    a.value=val.slice(0,50);
  }
}
function inputFocus(a){
  var tagName=$(a).prev()[0].tagName;
  if(tagName=="INPUT"){$(a).hide().prev().show().focus();return}
  if (tagName == "SELECT") { $(a).hide().prev().show(); return }
}
my_navSeting.ChoseNode = []
$("#myNavView").on("click", ".title", function () {
    var parent = $(this).parents(".pNode").children('.pTitle');
    if (parent && parent.length) {
        var pnode = parent[0]
        var index = $(pnode).attr("data-index")
        var mid = my_navSeting.getMuneNodeBySortIndex(index)
        window.defaultSelect = mid
        pnavid = $(pnode).attr("navid")
        cnavid = $(this).attr("navid")
        $('#previewMyNavTree .title').removeClass('choseNode')
        $(this).addClass('choseNode')
        $(pnode).addClass('choseNode')
        my_navSeting.ChoseNode = [pnavid, cnavid]
    }
})
my_navSeting.getMuneNodeBySortIndex = function (index) {
    var mymunenav = my_navSeting.MenuRootNode.Children || [];
    for (var i = 0; i < mymunenav.length; i++) {
        var obj = mymunenav[i];
        if (obj.index == index) { return obj.MuneId }
    }
}

//添加导航节点
var addFlag = false;
function addMyMenuView() {
  if (addFlag) { return }
  addFlag = true;
  var menuStr=getNewMenu();
  var data=my_navSeting.MiddleRows;
  for(var i=0;i<data.length;i++){
    var obj=data[i];
    obj.rowindex=i;
      if (!obj.title) {window.saveMuneListCheck = false }
      if (menuStr.indexOf("," + obj.sortid + ",") < 0) { window.saveMuneListCheck = false; }
  }
    if (!data || !data.length || !window.saveMuneListCheck) { window.saveMuneListCheck = true; addFlag = false;return }
  my_navSeting.updateMyMuneView(data);
  my_navSeting.MiddleRows = [];
  addFlag = false;
}

//更新右侧视图
var falseId = 0
my_navSeting.updateMyMuneView = function (datas) {
    if (!datas) { return }
    var mymunenav = my_navSeting.MenuRootNode.Children || [];
    falseId++;
    for (var i = 0; i < datas.length; i++) {
        var data = datas[i];
        var muneobj = this.getMuneNodeBySortId(data.sortid);
        var idx = muneobj.index;
        muneobj.Children.push({
            Children: [],
            Isleaf: true,
            Level: 1,
            Name: data.title,
            Open: true,
            Url: data.url,
            OldName: data.orititle,
            MenuID: data.MenuID,
            falseId: falseId,
            index: idx + "-" + (muneobj.Children||[]).length
        });
    }
    this.getMyNavView();
    focusandscroll("nav_xnid" + falseId)
    saveData()
}

//根据目录id获取目录对象
my_navSeting.getMuneNodeBySortId = function (muneid) {
    var mymunenav = my_navSeting.MenuRootNode.Children || [];
    for (var i = 0; i < mymunenav.length; i++) {
        var obj = mymunenav[i];
        if (obj.MuneId == muneid) { return obj }
    }
}

//模板添加节点

//我的导航目录集合字符串
function getNewMenu() {
    var data = my_navSeting.MenuRootNode.Children;
    var showmenu = 0
    window.soleMuneSign = 0;
    for (var i = 0; i < my_navSeting.MenuRootNode.Children.length; i++) {
        if (!my_navSeting.MenuRootNode.Children[i].IsHide) {
            showmenu++
        }
    }
    var str = "";
    falseId++
    if (!showmenu) {
        data.push({
            Children: [],
            Isleaf: false,
            Level: 0,
            Name: "" + ZLang("默认目录") + "",
            Open: true,
            Url: "",
            index: data.length,
            MuneId: defaultSelect,
            falseId: falseId
        });
    }
    for (var i = 0; i < data.length; i++) {
        data[i].index = i;
        str += data[i].MuneId + ",";
    }
    str = str.length ? "," + str : "";
    return str;
}

//节点移动
function changePos(a,s,m){
    if (m) {
        var indexs = $(a).parents("div.title")[0].getAttribute("data-index").split("-")
        var mymunenav = my_navSeting.MenuRootNode.Children || [];
        var munel = mymunenav.length;
    switch(s){
        case "up":
            if (indexs.length > 1) {
                var idex1 = indexs[0];
                var idex2 = indexs[1];
                if (indexs[0] == 0 && idex2 == 0) {
                    alert(""+ZLang("已经到顶了")+"")
                } else if (idex2 == 0) {
                    var obj = mymunenav[idex1].Children.splice(idex2, 1);
                    mymunenav[idex1 - 1].Children.push(obj[0]);
                } else {
                    var obj = mymunenav[idex1].Children[idex2];
                    mymunenav[idex1].Children[idex2] = mymunenav[idex1].Children[idex2 - 1];
                    mymunenav[idex1].Children[idex2 - 1] = obj
                }
            } else {
                if (indexs[0] == 0) {
                    alert(""+ZLang("已经到顶了")+"");
                } else {
                    var obj = mymunenav[indexs[0]];
                    mymunenav[indexs[0]] = mymunenav[indexs[0] - 1];
                    mymunenav[indexs[0] - 1] = obj;
                }
            }
      break
        case "down":
            if (indexs.length > 1) {
                var idex1 = indexs[0];
                var idex2 = indexs[1];
                var cl = mymunenav[idex1].Children.length;
                if (idex1 == munel - 1 && idex2 == cl - 1) {
                    alert(""+ZLang("已经到底了")+"");
                } else if (idex2 == cl - 1) {
                    var obj = mymunenav[idex1].Children.splice(idex2, 1);
                    mymunenav[idex1 * 1 + 1].Children.unshift(obj[0]);
                } else {
                    var obj = mymunenav[idex1].Children[idex2];
                    mymunenav[idex1].Children[idex2] = mymunenav[idex1].Children[idex2*1 + 1];
                    mymunenav[idex1].Children[idex2*1 + 1] = obj
                }
            } else {
                if (indexs[0] == munel - 1) {
                    alert(""+ZLang("已经到底了")+"");
                } else {
                    var obj = mymunenav[indexs[0]];
                    mymunenav[indexs[0]] = mymunenav[indexs[0]*1 + 1];
                    mymunenav[indexs[0]*1 + 1] = obj;
                }
            }
        break
        }
        updateMyNavView("", true,""); 
    return
  }
  var tr=a.parentNode.parentNode;;
  switch(s){
    case "up":
      var preTr=$(tr).prev();
      if(!preTr[0]){alert(""+ZLang("已经到顶了")+"")}else{
        var idx=$(tr).index();
        var idx2=preTr.index();
        var obj=my_navSeting.MiddleRows[idx];
        my_navSeting.MiddleRows[idx]=my_navSeting.MiddleRows[idx2]
        my_navSeting.MiddleRows[idx2]=obj;
          $(tr).insertBefore(preTr)
      }
    break
    case "down":
      var nextTr=$(tr).next();
      if(!nextTr[0]){alert(""+ZLang("已经到底了")+"")}else{
        var idx=$(tr).index();
        var idx2=nextTr.index();
        var obj=my_navSeting.MiddleRows[idx];
        my_navSeting.MiddleRows[idx]=my_navSeting.MiddleRows[idx2]
        my_navSeting.MiddleRows[idx2]=obj;
        $(tr).insertAfter(nextTr)
      }
      break
  }
}

//导航视图删除;
function del(a){
   var isMenu = 1;//默认是目录；
   var indexs = $(a).parents("div.title")[0].getAttribute("data-index").split("-");
   indexs.length > 1 ? isMenu = 0 : isMenu = 1;
   var mymunenav = my_navSeting.MenuRootNode.Children || [];
    if (isMenu) {
        mymunenav.splice(indexs[0], 1);
        my_navSeting.updateSelectMune()
   } else {
      var children = mymunenav[indexs[0]].Children;
      var delNode = children.splice(indexs[1], 1);
      my_navSeting.operateMenuId = delNode[0].MenuID
    }
    updateMyNavView();
}

function updateLeafNodeJson(ids){
  var data=my_navSeting.MenuRootNode.Children
  for(var i=0;i<data.length;i++){
    var mune=data[i].Children;
    for(var ii=0;ii<mune.length;ii++){
      var child=mune[ii];
      if(child.ID==ids){mune.splice(ii,1);break;}
    }
  }
}

function updateMenuPosJson(id,cid){
  var data=my_navSeting.MenuRootNode.Children
  var arr=[],idx;
  for(var i=0;i<data.length;i++){    
    idx=data[i].ID;
    if(idx==id||idx==cid){
      arr.push(i);
      if(arr.length>1){break;}
    }
  }
  if(arr.length<2){return}
  var obj=data[arr[0]];
  data[arr[0]]=data[arr[1]];
  data[arr[1]]=obj;
}

function updateLeafPosJson(id,cid){
  var data=my_navSeting.MenuRootNode.Children;
  var arr=[],idx,children,menu=undefined;
  for(var i=0;i<data.length;i++){
    if(arr.length>1){break;}
    children=data[i].Children;
    for(var ii=0;ii<children.length;ii++){
      idx=children[ii].ID;
      if(idx==id||idx==cid){
        if(menu==undefined){
          menu=i;
          arr.push(ii);
        }else{
          if(menu==i){//判断是否是同一目录下的子节点
            arr.push(ii);
          }
        }
      }
      if(arr.length>1){break;}
    }
  }
  if(arr.length<2){return}
  var menuChildren=data[menu].Children;
  var obj=menuChildren[arr[0]];
  menuChildren[arr[0]]=menuChildren[arr[1]];
  menuChildren[arr[1]]=obj; 
}

//添加目录弹层
function addMune(){
    if(!$("#add_menu_container")[0].offsetHeight){
        $("#mask").addClass("darkbg").show();
        $("#add_menu_container").show();
  }
}

//添加目录
function addMuneSave(a){
  var mune = $("#addMuneText").val().replace(/(^\s*)|(\s*$)/g, "");
  if(!mune){alert(""+ZLang("不允许为空")+"");return}
  if(mune.length>50){alert(""+ZLang("目录名称不能超过50个字符")+"");return}
    //更新目录对象
    var munesorts = my_navSeting.MenuRootNode.Children;
    falseId++
    munesorts.push({
        Children: [],
        Isleaf: false,
        Level: 0,
        Name: mune,
        Open: true,
        Url: "",
        index: munesorts.length,
        MuneId: munesorts.length,
        falseId: falseId
    });
    $("#addMuneText").val("");
    if (!a) {$("#mask").hide();$("#add_menu_container").hide();}
  //更新中间目录
    refreshSelect();
    my_navSeting.getMyNavView();
    focusandscroll("nav_xnid"+falseId)
    $('.title[navid="nav_xnid' + falseId + '"]').click()
    saveData()
}

//重填
function addMuneClean(){
  $("#addMuneText").val("");
}

//更新右侧导航视图
function updateMyNavView(disrefreshselect,disfreshStatus,disrefreshview){
    disrefreshselect ? "" : (my_navSeting.InitMune(),refreshSelect());
    disfreshStatus?"":initChooseStatus();
    disrefreshview ? "" : my_navSeting.getMyNavView(); saveData();
}

//查看原名
function viewOriName(a,e) {
  var oldname=a.getAttribute("oldname");
  if(oldname){
    $("#originName").text(oldname);
    resetOriNamePos(a);
    $("#originTips").show();
  }
}

//查看原名弹层位置
function resetOriNamePos(a){
 var text = $("#originTips").text() || ''
 var w = text.replace(/[^\u0000-\u00ff]/g, "aa").length * 8 + 6, l, t, l1;
 var targetPos=a.getBoundingClientRect?a.getBoundingClientRect():getElementPos(a);
 var left=targetPos.left;
 var top=targetPos.top;
 var docw=document.documentElement.clientWidth-20;
 var isexp=(left+7+w/2)>docw?true:false;
  if(isexp){l=docw-w-10}else{l=left+7-w/2-10}
  t=top-28-12;
  l1=left-l;
  $("#originTips .arrow").css("left",l1+"px")
 $("#originTips").css({left:l+"px",top:t+"px"})
 $("#originTips").width(w);
}

//修改视图节点名称
$('#myNavView').on('blur','input.nodeText',function(){
  var val = $(this).val().replace(/(^\s*)|(\s*$)/g, "");
  var indexs = $(this).parents("div.title")[0].getAttribute("data-index").split("-");
  $("#checkTreeName").attr("linkId",this.id);
  var title=this.getAttribute("title");
  var oldtitle=this.getAttribute("oldTitle");
  if(!val){
    this.value=oldtitle?oldtitle:title;
    if(oldtitle){this.setAttribute("title",oldtitle);}
    return ;
  }
  if(val.length>50){
    $(this).css("opacity",0);
    $("#checkTreeName").text(""+ZLang("节点名称不能超过50个字符")+"").show();
    var pos=$(this)[0].getBoundingClientRect?$(this)[0].getBoundingClientRect():getElementPos(this);
    $("#checkTreeName").css({"left":pos.left+"px","top":pos.top+"px"});
    if(!oldtitle){this.setAttribute("oldTitle",title);}
    this.setAttribute("title",val);
    return ;
    }
    if (val == title) {
        return
    }
  this.setAttribute("title", val);
  var idex1=indexs[0];
  var idex2 = indexs[1];
  var munenav = my_navSeting.MenuRootNode.Children
    if (indexs.length > 1) {
      munenav[idex1].Children[idex2].Name = val;
  } else {
      munenav[idex1].Name = val;
    }
    refreshSelect();
    my_navSeting.getMyNavView();
    saveData()
})


$("#mask,span.closeMenu").click(function () {
   $("#add_menu_container").hide();
   $("#multipleModel").hide();
   $("#mask").removeClass("darkbg").hide();
})

//修改节点校验信息
function hideCheckTips(a){
  var linkId=$(a).attr("linkId");
  if(!linkId){return;}
  $(a).hide();
  $("#"+linkId).css("opacity",1).focus();
}

//获取元素位置
function getElementPos(ele) {
  if (!ele) { return; }
  var actualTop = ele.offsetTop;
  var actualLeft = ele.offsetLeft;
  var current = ele.offsetParent;
  while ((current && current.tagName != "BODY")) {
      actualTop += current.offsetTop;
      actualLeft += current.offsetLeft
      current = current.offsetParent;
  }
  return {left:actualLeft,top:actualTop};
}


//左侧树勾选状态维护
my_navSeting.KeepChooseStatus=function(){
  var maptree=my_navSeting.TreeMap;
  for (var n in maptree) {
      if (!maptree[n]["leftMune"]) {continue }
    for(var ii=0;ii<maptree[n]["leftMune"].length;ii++){
      if(maptree[n]["rightMune"]&&maptree[n]["rightMune"].length){
        maptree[n]["leftMune"][ii].IsChoose=true
      }else{
        var flag=true
        for(var iii=0;iii<my_navSeting.MiddleRows.length;iii++){
          if(n==my_navSeting.MiddleRows[iii].url){
            flag=false;break;
          }
        }
        if(flag){maptree[n]["leftMune"][ii].IsChoose=false}else{maptree[n]["leftMune"][ii].IsChoose=true} 
      }
    }
  }
  my_navSeting.getStandarNavView()
}

function initChooseStatus(){
  // console.time("initChooseStatus")
  my_navSeting.TreeMap=[];
  InitMapTree(my_navSeting.MenuRootNode.Children,"rightMune")
  InitMapTree(my_navSeting.LeftRootNode.Children,"leftMune")
  my_navSeting.KeepChooseStatus();
  // console.timeEnd("initChooseStatus")
}

$("#treeNav").on("click","div.pTitle>.tvw_icon,div.pTitle>.text",function(){
  var title=$(this).parent();
  var indexArr=title.attr("data-index").split("-");
  var data=my_navSeting.LeftRootNode;
  for(var i=0;i<indexArr.length;i++){
    data=data.Children[indexArr[i]]
  }
  data.Open=!data.Open;
})

$("#myNavView").on("click","div.pTitle>.tvw_icon",function(){
  var title=$(this).parent();
  var indexArr=title.attr("data-index");
  var data=my_navSeting.MenuRootNode.Children[indexArr];
  data.Open=!data.Open;
})


function InitMapTree(data,key){
  for(var i=0;i<data.length;i++){
      var url = data[i].Url;
      if (url && data[i].Isleaf) {
          if(my_navSeting.TreeMap[url]){
            my_navSeting.TreeMap[url][key]?my_navSeting.TreeMap[url][key].push(data[i]):my_navSeting.TreeMap[url][key]=[data[i]]
          }else{
            my_navSeting.TreeMap[url]=[];
            my_navSeting.TreeMap[url][key]=[data[i]];
          }
      }else{
      InitMapTree(data[i].Children,key)
    }
  }
}

function resizeWindow() {
    var h = document.documentElement.clientHeight;
    $("#comm_navSet_panle").height(h - $("#comm_itembarbg")[0].offsetHeight);
    $("#previewMyNavTree").height(h - $("#nav_top_box").height()-100);
    $("#mask").hide();
    $("#multipleModel").hide();
    $("#add_menu_container").hide();
}
$(window).resize(function () {
    resizeWindow()
})

//页面设置内容显示修改
my_navSeting.initPageContent = function () {
    if (!my_navSeting.isFromTemplate) { return }
    $("#comm_itembarText span").html(""+ZLang("导航模板设置")+"");
    var editNav = $("#addNavs .editMyNav")
    var editNavTitle = editNav.text();
    editNav.text(ZLang("编辑导航模板"));
    var prevNav = $("#navView .myNavPreview");
    var prevNavTitle = prevNav.text();
    prevNav.text(ZLang("导航模板效果预览"));
    //中间编辑底部按钮处理
    if (window.DataSource.IsShowMyMenuSet){$("#nav_control input").hide().siblings()[0].innerHTML =""+ZLang("进入系统默认显示此导航")+""; }
}

//获取参数；
my_navSeting.getRequestParamVal = function (name) {
    var reg = new RegExp("(^|&)" + name + "=([^&]*)(&|$)", "i");
    var r = window.location.search.substr(1).match(reg);
    if (r != null) return unescape(r[2]); return "";
}
//预览标准导航的界面
function previewPage(a) {
    if (!a) { return }
    var parent = a.parentNode;
    var url = parent.getAttribute("url");
    window.open("../../" + url, "", "height=800,width=1200,left=410,top=30,scrollbars=yes");
}
//添加模板参数,isaddparam是否是追加参数;true,用"&"连接;false,用"?"连接
function addtemplateparam(isaddparam) {
    return my_navSeting.isFromTemplate ? ((isaddparam ? "&" : "?") + "MenuTemplateID=" + my_navSeting.isFromTemplate) : "";
}

//一键整理
function onesorting() {
    var mymunestring = JSON && JSON.stringify(my_navSeting.MenuRootNode.Children || [], function (key,value) {
        if (key == "parent" && typeof value === 'object') {
            return;
        }
        return value;
    });
    var mymunenav = JSON && JSON.parse(mymunestring);
    var munemap = {};
    var repeatMune = [], repeatNodes = [];
    for (var i = 0; i < mymunenav.length; i++) {
        var key = mymunenav[i].Name;
        if (munemap[key]) {
            var m = "【" + key + "】";
            if (repeatMune.indexOf(m)<0) { repeatMune.push(m) };
            munemap[key] = removeRepeatObj(munemap[key].concat(mymunenav[i].Children), "Url", repeatNodes, mymunenav[i]);
            mymunenav.splice(i, 1);
            i--;
        } else {
            munemap[key] = removeRepeatObj(mymunenav[i].Children, "Url", repeatNodes, mymunenav[i]);
        }
    }

    for (var i = 0; i < mymunenav.length; i++) {
        var title = mymunenav[i].Name;
        mymunenav[i].index = i;
        for (var n in munemap) {
            if (n == title) {
                mymunenav[i].Children = munemap[n];
                for (var ii = 0; ii < mymunenav[i].Children.length; ii++) {
                    mymunenav[i].Children[ii].index = i + "-" + ii;
                }
                break;
            }
        }
    }
    var munel = repeatMune.length;
    var nodel = repeatNodes.length;
    if (!munel && !nodel) { alert(""+ZLang("没有要去重的目录和导航节点")+"。"); return }
    var str = ""+ZLang("存在")+""+(munel ? munel + ""+ZLang("个导航目录重复")+"" : "") + (munel && nodel ? ""+ZLang("和")+"" : "") + (nodel ? nodel + ""+ZLang("处导航菜单重复")+"" : "") +"，"+ZLang("是否要进行去重？")+""
    if (confirm(str)) {
        my_navSeting.MenuRootNode.Children = mymunenav;
        updateMyNavView();
    }
}

//修改树节点属性
my_navSeting.ModifyLeafNodesAttr = function (datas,attr) {
    for (var i = 0; i < datas.length; i++) {
        var data = datas[i];
        for (n in attr) {
            data[n] = attr[n]
        }
        my_navSeting.ModifyLeafNodesAttr(data.Children, attr)
    }
}

function clearallmenu() {
    if (window.confirm(""+ZLang("您确定要清除导航吗？")+""))
    {
        my_navSeting.MenuRootNode.Children = [];
        updateMyNavView();
    }
}

//数组对象去重
function removeRepeatObj(arr,keyid,repeatnodes,parantnode) {
    var newarr = [];
    var mapobj = {};
    for (var i = 0; i < arr.length; i++) {
        var key = arr[i][keyid];
        if (!mapobj[key]) {
            mapobj[key] = true;
            newarr.push(arr[i]);
        } else if (repeatnodes){
            var str = "【" +(parantnode && parantnode.Name || "") + "|" + (arr[i].Name)+ "】";
            if (repeatnodes.indexOf(str) < 0) { repeatnodes.push( str ) }
        }
    }
    return newarr;
}

function saveData() {
    var datas = my_navSeting.MenuRootNode.Children;
    var dataJSON = JSON && JSON.stringify(datas, function (key, value) {
        if (key == "parent" && typeof value === 'object') {
            return;
        }
        return value;
    });
    var mydefnav = document.getElementById("defaultNav");
    var type;
    if (mydefnav.offsetHeight) { type = mydefnav.checked ? 1 : 0; } else { type = 1 }
    $.ajax({
    url:"../../SYSN/json/comm/MyMenuApi.ashx?actionName=SaveMyMenuByJsonString" + addtemplateparam(1),
        data: { postbody: dataJSON, mydefnav: type },
    dataType:"text",
    type:"POST",
    success: function (res) {
        if(res){
        var s=eval("("+res+")");
            if (s.Sucess == 1) {
                //alert(""+ZLang("保存成功！")+"")
                var pageopenstyle = window.top.GetPageOpenStyleInfo && window.top.GetPageOpenStyleInfo().currOpenStyle;
                var ispopwin = pageopenstyle == "tag" ? false : true;
                if (window.parent != window || !ispopwin) {
                    var leftIframe = window.top.document.getElementById("frmbody").contentWindow.document.getElementById("leftFrame");
                    var winparent = leftIframe.contentWindow;
                    winparent.updateMyComNav();
                    return;
                }
                if (window.opener) { window.opener.location.reload(); return }
            }
        }
    }
    })
}

//节点拖拽
function dragTreeNode(a) {
    var dragTarget = window.event.srcElement;
    if (!dragTarget.getAttribute("dragSign")) {
        var classn = $(dragTarget).attr("class");
        if (classn.indexOf("icon_n1") >= 0 || classn.indexOf("aspectSpace") >= 0) { a = dragTarget.parentNode } else { return }
    }
    window.NavSetPageZoomC = document.body.style && document.body.style.zoom || 1;
    window.CurrNodeType = a.getAttribute("class").indexOf(" lfTitle") >= 0 ? 1 : 0;//0表示目录；1表示节点
    window.beginDragNodeObject = window.CurrNodeType ? a : a.parentNode;
    window.defonselectstart = document.onselectstart;
    window.defonmouseup = document.onmouseup;
    window.defonmousemove = document.onmousemove;
    window.currDragEle = document.getElementById("currMoveDiv");
    document.body.style.cursor = "move";
    var movediv = currDragEle;
    var childNodeHtml = CurrNodeType ? "" : $(a).next()[0].innerHTML;
    movediv.innerHTML = "<div style='height:" + a.offsetHeight + "px;line-height: 25px;padding-left:20px;'>" + $(a).find("input").val() + "</div>" + "<ul class='tree_view'>"+childNodeHtml+"</ul>"
    movediv.style.height = a.parentNode.offsetHeight + "px";
    movediv.style.width = a.parentNode.offsetWidth - 80 + "px";
    var previewMyNav = document.getElementById("previewMyNavTree");
    var myNavPos = GetObjectPos(previewMyNav);
    var scrollT = previewMyNav.scrollTop;
    var divs = $(previewMyNav).find(CurrNodeType ? ".title" : ".pNode");
    window.cardsPosArray = new Array();
    for (var i = 0; i < divs.length; i++) {
        var domDiv = divs[i];
        var xy = GetObjectPos(domDiv);
        window.cardsPosArray[i] = {
            obj: domDiv,
            x1: (xy.left - myNavPos.left) * NavSetPageZoomC,
            y1: (xy.top - myNavPos.top) * NavSetPageZoomC,
            x2: (xy.left * 1 + domDiv.offsetWidth - myNavPos.left) * NavSetPageZoomC,
            y2: (xy.top * 1 + domDiv.offsetHeight - myNavPos.top) * NavSetPageZoomC 
        }
    }
    document.onselectstart = function () {
        return false;
    }
    document.onmousemove = function () {
        //处理滚动条    
        var previewMyNav = document.getElementById("previewMyNavTree");
        var myNavPos = GetObjectPos(previewMyNav);
        var sTop = previewMyNav.scrollTop;
        var div = window.currDragEle;
        var _h = window.event.clientY - myNavPos.top * NavSetPageZoomC;
        var _top = (_h < 0 || _h > myNavPos.height ? (_h > myNavPos.height ? sTop + _h - myNavPos.height : sTop + _h) : sTop) * NavSetPageZoomC
        var _sleft = document.documentElement.scrollLeft || document.body.scrollLeft
        previewMyNav.scrollTop = _top / NavSetPageZoomC;
        var x = window.event.clientX - myNavPos.left * NavSetPageZoomC;
        var y = window.event.clientY - myNavPos.top * NavSetPageZoomC;
        div.style.left = 30 + "px";
        div.style.top = parseInt((y - 5) / NavSetPageZoomC) + "px";
        if (div.style.display != "block") {
            div.style.display = "block"
        }

        window.isUpOutFirstEleArea = !CurrNodeType && y < 20 ? true : false;
        for (var i = 0; i < window.cardsPosArray.length; i++) {
            var o = window.cardsPosArray[i];
            if ((x * 1 + _sleft) > o.x1 && (x * 1 + _sleft) < o.x2 && (y * 1 + _top) > o.y1 && (y * 1 + _top) < o.y2 || isUpOutFirstEleArea) {//20是previewMyNavTree的padding-top值
                if (window.hotNodeObject != o.obj || isUpOutFirstEleArea || (!isUpOutFirstEleArea && window.hotNodeObject.children[0].getAttribute("data-index")=="0")) {
                    var candrag = true
                    if (window.canCardviewItemDragEnd) {
                        candrag = window.canCardviewItemDragEnd(beginDragNodeObject, o.obj)
                    }
                    if (window.hotNodeObject) {
                        window.hotNodeObject.style.borderBottomColor = "#FFF";
                        window.hotNodeObject.style.borderTopColor = "#FFF";
                    }
                    if (candrag == true) {
                        isUpOutFirstEleArea ? o.obj.style.borderTopColor = "#4fa1e5": o.obj.style.borderBottomColor = "#4fa1e5";
                        window.hotNodeObject = o.obj;
                    } else {
                        window.hotNodeObject = null;
                        return;
                    }
                }
                return;
            } else {
                //console.log("x=" + x + "----" + "x1=" + o.x1 + "----" + "x2=" + o.x2 + "----" + "y=" + y + "----" + "y1=" + o.y1 + "----" + "y2=" + o.y2)//异常监听
            }
        }
    }
    document.onmouseup = function () {
        document.onselectstart = null;
        document.body.style.cursor = "";
        document.onmousemove = window.defonmousemove;
        document.onmouseup = window.defonmouseup;
        window.currDragEle.style.display = "none";
        window.currDragEle.innerHTML = "";
        if (window.hotNodeObject) {
            if (window.beginDragNodeObject == window.hotNodeObject) {
                window.hotNodeObject.style.borderBottomColor = "#FFF";
            } else {
                if (window.onNodeItemDragEnd) {
                    window.onNodeItemDragEnd(window.beginDragNodeObject, window.hotNodeObject)
                }
            }
        }
    }
}

//获取元素的位置
function GetObjectPos(element, model) {
    if (arguments.length > 2 || element == null) {
        return null;
    }
    var elmt = element;
    var offsetTop = elmt.offsetTop;
    var offsetLeft = elmt.offsetLeft;
    var offsetWidth = elmt.offsetWidth;
    var offsetHeight = elmt.offsetHeight;
    elmt = elmt.offsetParent;
    while (elmt) {
        offsetTop += elmt.offsetTop - elmt.scrollTop;
        offsetLeft += elmt.offsetLeft - elmt.scrollLeft;
        elmt = elmt.offsetParent;
    }
    return {
        top: offsetTop,
        left: offsetLeft,
        width: offsetWidth,
        height: offsetHeight
    };
}

//元素位置更新
window.onNodeItemDragEnd = function (ele1, ele2) {
    ele2.style.borderBottomColor = "#FFF";
    ele2.style.borderTopColor = "#FFF";
    window.hotNodeObject = null;
    var indexs1 = (CurrNodeType ? ele1 : ele1.children[0]).getAttribute("data-index").split("-");
    var indexs2 = (CurrNodeType ? ele2 : ele2.children[0]).getAttribute("data-index").split("-");
    var mymunenav = my_navSeting.MenuRootNode.Children;
    var mune1 = mymunenav[indexs1[0]];
    var mune2 = mymunenav[indexs2[0]];
    if (CurrNodeType) {
        var ismune = ele2.getAttribute("class").indexOf(" pTitle") >= 0 ? true : false;
        var node = mune1.Children.splice(indexs1[1], 1)[0];
        if (ismune) {
            mune2.Children.unshift(node);
        } else {
            mune2.Children.splice(indexs2[1] * 1 + 1, 0, node);
        }
        var arr = [mune1, mune2];
        for (var i = 0; i < arr.length; i++) {
            for (var ii = 0; ii < (arr[i].Children || []).length; ii++) {
                arr[i].Children[ii].index = i + "-" + ii;
            }
        }
        refreshSelect();
        my_navSeting.getMyNavView();
        saveData()
        var id = ele1.getAttribute("navid")
        if (id && my_navSeting.ChoseNode && my_navSeting.ChoseNode.indexOf(id) > -1) {
            $('.title[navid="' + id + '"]').click()
        }
        return 
    }
    if (indexs1[0] == indexs1[1]) { return }
    mymunenav.splice(indexs2[0] * 1 + (isUpOutFirstEleArea?0:1), 0, mune1);
    indexs1[0]*1 > indexs2[0]*1 ? mymunenav.splice(indexs1[0] * 1 + 1, 1) : mymunenav.splice(indexs1[0] * 1, 1);
    for (var i = 0; i < mymunenav.length; i++) {
        mymunenav[i].index = i;
        for (var ii = 0; ii < (mymunenav[i].Children || []).length; ii++) {
            mymunenav[i].Children[ii].index = i + "-" + ii;
        }
    }
    refreshSelect();
    my_navSeting.getMyNavView();
    saveData()
}

//拖动结束
window.canCardviewItemDragEnd = function (srcElement, newElement) {
    if (srcElement == newElement) {
        return false;
    } else {
        return true;
    }
}

function searchKeyWords(a) {
    var input = $(a).prev()[0];
    var k = (input&&input.value || "").trim();
    if (!k) {
        initLeftNav()
        return
    }
    my_navSeting.LeftleafNodes = window.leafNodes_leftNav || [];//左侧导航末级节点;
    my_navSeting.ModifyLeafNodesAttr(my_navSeting.LeftRootNode.Children, { IsHide: true });
    var isSearched = KeepLeafNodesDisplayByKeyWords(k);
    isSearched ? ($("#seachBlank").hide(), my_navSeting.getStandarNavView(), $("#leftMenu").show(), $("#treeNav").show()) : showBlank();
}
function KeepLeafNodesDisplayByKeyWords(k) {
    var flag = false;
    var IsNavLeftActivedReset = true;
    for (var i = 0; i < my_navSeting.LeftleafNodes.length; i++) {
        var node = my_navSeting.LeftleafNodes[i];
        if (node.Name.indexOf(k) >= 0) {
            node.IsHide = false;
            node.Open = true
            if (!flag) { flag = node; }
            var nd = node.parent;
            while (nd && nd.ID) {
                nd.IsHide = false;
                nd.Open = true
                nd = nd.parent;
                if (IsNavLeftActivedReset && nd.Level==0 && (nd.index*1) == window.navLeftActived) { IsNavLeftActivedReset = false }
            }
        }
    }
    if (IsNavLeftActivedReset && flag) {
        var pflag = flag.parent;
        while (pflag) {
            if (pflag.Level == 0) { window.navLeftActived = pflag.index * 1; break }
            pflag = pflag.parent;
            pflag.Open = true
        }
    }
    return flag;
}
function setSelectionRange(input, selectionStart, selectionEnd) {
    if (input.setSelectionRange) {
        input.focus();
        input.setSelectionRange(selectionStart, selectionEnd);
    }else if (input.createTextRange) {
        var range = input.createTextRange();
        range.collapse(true);
        range.moveEnd('character', selectionEnd);
        range.moveStart('character', selectionStart);
        range.select();
    }
}
function focusandscroll(id) {
    try {
        var input = $('#previewMyNavTree .title[navid="' + id + '"] input.nodeText')
        if (!input || !input.length) {
            return
        }
        var endpos = input.val().length
        setSelectionRange(input[0], endpos, endpos);
    } catch (err) {
        console.log(err)
    }
}
function initLeftNav() {
    $("#search-input").val("");
    my_navSeting.LeftleafNodes = window.leafNodes_leftNav || [];
    my_navSeting.ModifyLeafNodesAttr(my_navSeting.LeftRootNode.Children, { IsHide: false, Open: false });
    // 展开第一个节点
    for (var i = 0; i < my_navSeting.LeftRootNode.Children.length; i++) {
        openFirstNode(my_navSeting.LeftRootNode.Children[i])
    }
    window.navLeftActived = 0;
    my_navSeting.getStandarNavView();
    $("#seachBlank").hide();
    $("#leftMenu").show();
    $("#treeNav").show();
}
function showBlank() {
    $("#leftMenu").hide();
    $("#treeNav").hide();
    if ($("#seachBlank")[0]) { $("#seachBlank").show() } else {
        $("#standarNav").append("<div id='seachBlank' class='" + ZLang("zh-cn") + "'></div>");
    }
}
$("#search-input").keydown(function () {
    var keycode = window.event.keyCode;
    if (keycode == 13) {
        var button = $(".navsearch-btn");
        searchKeyWords(button[0]);
    }
})

my_navSeting.findNodeById = function (id, node) {
    if (node.ID === Number(id)) {
      return node;
    }
    if (node.Children && node.Children.length) {
      for (var i = 0; i < node.Children.length; i++) {
        var n = this.findNodeById(id, node.Children[i]);
        if (n) {
          return n;
        }
      }
    }
    return null;
}