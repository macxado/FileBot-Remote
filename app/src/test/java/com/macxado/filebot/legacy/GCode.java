package com.macxado.filebot.legacy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

/** Genera los fragmentos Groovy que se ejecutan en el servidor (Java puro, testeable en JVM). */
public final class GCode {
    public static String b64(String s) { return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8)); }

    /** Expresión Groovy que decodifica un texto pasado en base64 (evita problemas de comillas). */
    public static String str(String s) { return "new String('" + b64(s) + "'.decodeBase64(),'UTF-8')"; }

    public static String list(List<String> l) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < l.size(); i++) sb.append(i > 0 ? "," : "").append(str(l.get(i)));
        return sb.append("]").toString();
    }

    /** Las marcas se construyen en Groovy ('<<<'+'JSON') para que no aparezcan en el eco del comando. */
    static final String EMIT = "def emit={o->println('<<<'+'JSON');println groovy.json.JsonOutput.toJson(o);println('JSON'+'>>>')};";

    public static String wrap(String body) { return EMIT + "try{" + body + "}catch(Throwable e){emit([error:e.toString()])}"; }

    public static final String PROBE = EMIT + "emit([ok:1]);";

    static final String VIDEO = "(?i).*\\\\.(mkv|mp4|avi|m4v|ts|mov|wmv|mpg|mpeg|m2ts|webm|iso|divx|flv)$";

    /**
     * Utilidades TMDB con dos estrategias:
     *  A) tm.request(ruta, params, locale) — JSON crudo de la API de TMDB.
     *  B) API de alto nivel de FileBot (searchMovie / TheMovieDB_TV.search / getSeriesInfo / getMovieInfo / getArtwork).
     */
    static final String TMDB = "def tm=net.filebot.WebServices.TheMovieDB;"
            + "def tv=null;try{tv=net.filebot.WebServices.TheMovieDB_TV}catch(Throwable e){};"
            + "def dbg=[];"
            + "def L={String l->Locale.forLanguageTag(l)};"
            + "def rq={String p,Map m,String l->tm.request(p,m,L(l))};"
            + "def yr={r->((r.first_air_date?:r.release_date)?:'').toString().take(4)};"
            + "def lst={x->x==null ? [] : (x instanceof Collection?x as List:(x.getClass().isArray()?x as List:[x]))};"
            + "def show={o->try{def s=groovy.json.JsonOutput.toJson(o);s.size()>300?s.take(300)+'…':s}catch(Throwable e){String.valueOf(o).take(300)}};"
            + "def P={o,String n->try{o?.\"$n\"}catch(Throwable e){null}};"
            // getArtwork(int,Locale) en FileBot 5.3; versiones antiguas: getArtwork(int,String,Locale)
            + "def arts={svc,id,String l->def a=null;try{a=lst(svc.getArtwork(id as int,L(l)))}catch(Throwable e){try{a=lst(svc.getArtwork(id as int,'posters',L(l)))}catch(Throwable e2){dbg<<'artwork:'+e2}};a?:[]};"
            + "def isPoster={x->[P(x,'category'),P(x,'tags'),P(x,'type')].findAll{it!=null}.toString().toLowerCase().contains('poster')};"
            + "def poster={id,boolean mv->def svc=mv?tm:tv;if(svc==null)return null;def a=arts(svc,id,'es-ES');def p=a.find{isPoster(it)};"
            + "if(!p){a=arts(svc,id,'en-US');p=a.find{isPoster(it)}};def u=p?P(p,'url'):null;u?u.toString():null};"
            + "def tvSearch={String q,String l->def r=null;try{r=tv.search(q,L(l))}catch(Throwable e){dbg<<'tv.search:'+e;try{r=tv.fetchSearchResult(q,L(l))}catch(Throwable e2){dbg<<'tv.fetch:'+e2}};lst(r)};"
            + "def tvInfo={s,id,String l->def r=null;try{r=tv.getSeriesInfo(s,L(l))}catch(Throwable e){try{r=tv.getSeriesInfo(id as int,L(l))}catch(Throwable e2){dbg<<'seriesInfo:'+e2}};r};";

    public static String search(String query, String db) { return search(query, db, "es-ES"); }

    public static String search(String query, String db, String lang) {
        boolean movie = "movie".equals(db);
        String t = movie ? "movie" : "tv";
        return TMDB + "def Q=" + str(query) + ";def T='" + t + "';def MV=" + movie + ";def LG=" + str(lang) + ";def via=null;def out=[];"
                // A
                + "try{def es=rq('search/'+T,[query:Q],'es-ES');def rs=lst(P(es,'results'));"
                + "if(rs){def en=null;out=rs.take(12).collect{r->def ov=r.overview;"
                + "if(!ov){try{if(en==null){en=rq('search/'+T,[query:Q],'en-US')};ov=lst(P(en,'results')).find{it.id==r.id}?.overview}catch(Throwable e){}};"
                + "[id:r.id,title:(r.name?:r.title),original:(r.original_name?:r.original_title),year:yr(r),overview:ov?:'',poster:r.poster_path,db:T]};via='request'}"
                + "else dbg<<('A:'+(es==null?'null':es.getClass().name)+' '+show(es))}catch(Throwable e){dbg<<'A:'+e};"
                // B
                + "if(!out){try{"
                + "if(MV){out=lst(tm.searchMovie(Q,L(LG))).take(8).collect{m->def id=P(m,'tmdbId')?:P(m,'id');def ov='';"
                + "try{ov=P(tm.getMovieInfo(m,L(LG),false),'overview')?:''}catch(Throwable e){dbg<<'info:'+e};"
                + "[id:id,title:P(m,'name'),original:null,year:(P(m,'year')?:'').toString(),overview:ov,poster:poster(id,true),db:T]}}"
                + "else{out=tvSearch(Q,LG).take(8).collect{s->def id=P(s,'id');def y='';def ov='';"
                + "def si=tvInfo(s,id,LG);y=(P(P(si,'startDate'),'year')?:'').toString();ov=P(si,'overview')?:'';"
                + "[id:id,title:P(s,'name'),original:null,year:y,overview:ov,poster:poster(id,false),db:T]}};"
                + "via='api'}catch(Throwable e){dbg<<'B:'+e}};"
                + "emit([results:out,via:via,debug:dbg]);";
    }

    public static String details(String idsJson) {
        return TMDB + "def ids=new groovy.json.JsonSlurper().parseText(" + str(idsJson) + ");"
                + "def out=ids.collect{x->def mv=x.db=='movie';def id=x.id as int;def r=null;"
                // A
                + "try{def p=(mv?'movie/':'tv/')+id;def a=rq(p,[:],'es-ES');if(P(a,'id')||P(a,'name')||P(a,'title')){def ov=a.overview;"
                + "if(!ov){try{ov=rq(p,[:],'en-US').overview}catch(Throwable e){}};"
                + "r=[db:x.db,id:id,title:(a.name?:a.title),year:yr(a),overview:ov?:'',poster:a.poster_path,seasons:a.number_of_seasons,via:'request']}"
                + "else dbg<<('A:'+show(a))}catch(Throwable e){dbg<<'A:'+e};"
                // B
                + "if(r==null){try{def t=null,y='',ov='';"
                + "if(mv){def m=null;try{m=Class.forName('net.filebot.web.Movie').newInstance(id)}catch(Throwable e){m=lst(tm.searchMovie(String.valueOf(id),L('es-ES'))).find{true}};"
                + "def mi=tm.getMovieInfo(m,L('es-ES'),false);t=P(mi,'name');y=(P(mi,'year')?:P(m,'year')?:'').toString();ov=P(mi,'overview')?:''}"
                + "else{def si=tvInfo(null,id,'es-ES');if(si==null)throw new Exception('getSeriesInfo');t=P(si,'name');y=(P(P(si,'startDate'),'year')?:'').toString();ov=P(si,'overview')?:''};"
                + "r=[db:x.db,id:id,title:t,year:y,overview:ov,poster:poster(id,mv),via:'api']}catch(Throwable e){dbg<<'B:'+e;r=[db:x.db,id:id,error:e.toString()]}};"
                + "r};emit([results:out,debug:dbg]);";
    }

    /** Ficheros de vídeo sueltos (no recursivo) de una carpeta. */
    public static String listDir(String path) { return listDir(path, false); }

    /** Contenido directo de una carpeta. all=false: solo vídeos sueltos; all=true: todo (sin ocultos) y carpetas con fecha. */
    public static String listDir(String path, boolean all) {
        return "def d=new File(" + str(path) + ");def V='" + VIDEO + "';def ALL=" + all + ";"
                + "emit((d.listFiles()?:[]).findAll{!it.name.startsWith('.')&&(it.isDirectory()?ALL:(ALL||it.name==~V))}.sort{it.name.toLowerCase()}"
                + ".collect{it.isDirectory() ? [path:it.path,dir:true,mtime:it.lastModified()] : [path:it.path,size:it.length(),mtime:it.lastModified(),video:(it.name==~V)]});";
    }

    /** Reglas comunes de seguridad para el gestor de archivos. */
    private static String guard(List<String> prot, String base) {
        return "def prot=" + list(prot) + ";def B=" + str(base) + ";"
                + "def within={String p->B=='/'?p.startsWith('/'):p.startsWith(B+'/')};"
                + "def depth={String p->B=='/'?p.count('/'):p.substring(B.length()).count('/')};"
                // no se tocan la raíz, las carpetas protegidas ni nada que las contenga
                + "def locked={String cp->if(!within(cp))return true;if(depth(cp)<2)return true;return prot.any{r->(cp==r)||r.startsWith(cp+'/')}};";
    }

    /** Borrar ficheros/carpetas (recursivo). Nunca la raíz, sus hijos directos ni las carpetas protegidas. */
    public static String delete(String pathsJson, List<String> prot, String base) {
        return "def items=new groovy.json.JsonSlurper().parseText(" + str(pathsJson) + ");" + guard(prot, base)
                + "emit(items.collect{p->def f=new File(p);"
                + "if(!f.exists())return [path:p,ok:false,error:'E:missing:'+p];"
                + "def cp=f.canonicalPath;if(locked(cp))return [path:p,ok:false,error:'E:protected'];"
                + "def ok=f.isDirectory()?f.deleteDir():f.delete();"
                + "if(ok)return [path:p,ok:true];return [path:p,ok:false,error:'E:rename:delete']});";
    }

    /** Mover o copiar a una carpeta. No sobrescribe; mover entre discos = copiar + borrar. */
    public static String transfer(String pathsJson, String dest, boolean copy, List<String> prot, String base) {
        return "def items=new groovy.json.JsonSlurper().parseText(" + str(pathsJson) + ");" + guard(prot, base)
                + "def D=new File(" + str(dest) + ");def C=" + copy + ";"
                + "def cpTree;cpTree={File a,File b->if(a.isDirectory()){b.mkdirs();(a.listFiles()?:[]).each{c->cpTree(c,new File(b,c.name))}}"
                + "else{java.nio.file.Files.copy(a.toPath(),b.toPath(),java.nio.file.StandardCopyOption.COPY_ATTRIBUTES)}};"
                + "if(!D.isDirectory()){emit(items.collect{p->[from:p,ok:false,error:'E:not_dir:'+D.path]});return};"
                + "def dc=D.canonicalPath;if(!(dc==B||within(dc))){emit(items.collect{p->[from:p,ok:false,error:'E:outside:'+B]});return};"
                + "emit(items.collect{p->def f=new File(p);"
                + "if(!f.exists())return [from:p,ok:false,error:'E:missing:'+p];"
                + "def cp=f.canonicalPath;if(!within(cp)||(!C&&locked(cp)))return [from:p,ok:false,error:'E:protected'];"
                + "if(dc==cp||dc.startsWith(cp+'/'))return [from:p,ok:false,error:'E:into_self:'+f.name];"
                + "def t=new File(D,f.name);if(t.exists())return [from:p,to:t.path,ok:false,error:'E:exists:'+f.name];"
                + "try{if(C){cpTree(f,t)}else{def ok=f.renameTo(t);"
                + "if(!ok){try{java.nio.file.Files.move(f.toPath(),t.toPath())}catch(Throwable e){cpTree(f,t);if(f.isDirectory())f.deleteDir() else f.delete()}}};"
                + "[from:p,to:t.path,ok:t.exists()&&(C||!f.exists())]}catch(Throwable e){[from:p,to:t.path,ok:false,error:'E:rename:'+e]}});";
    }

    /** Crear una carpeta dentro de otra. */
    public static String mkdir(String parent, String name, String base) {
        return "def P=new File(" + str(parent) + ");def N=" + str(name) + ".trim();def B=" + str(base) + ";"
                + "def within={String p->p==B||(B=='/'?p.startsWith('/'):p.startsWith(B+'/'))};"
                + "if(!N||N.contains('/')||N=='.'||N=='..'){emit([error:'E:invalid_name']);return};"
                + "if(!P.isDirectory()||!within(P.canonicalPath)){emit([error:'E:outside:'+B]);return};"
                + "def t=new File(P,N);if(t.exists()){emit([error:'E:exists:'+N]);return};"
                + "if(t.mkdirs()){emit([ok:true,path:t.path])}else{emit([error:'E:rename:mkdir'])};";
    }

    /** Tamaño, número de ficheros/carpetas y fecha (recorre como mucho 50 000 elementos). */
    public static String info(String pathsJson) {
        return "def items=new groovy.json.JsonSlurper().parseText(" + str(pathsJson) + ");"
                + "emit(items.collect{p->def f=new File(p);if(!f.exists())return [path:p,error:'E:missing:'+p];"
                + "long sz=0;int nf=0,nd=0,seen=0;"
                + "if(f.isDirectory()){def st=[f];while(st&&seen<50000){def d=st.pop();(d.listFiles()?:[]).each{c->seen++;if(c.isDirectory()){nd++;st<<c}else{nf++;sz+=c.length()}}}}"
                + "else{sz=f.length();nf=1};"
                + "[path:p,dir:f.isDirectory(),size:sz,files:nf,dirs:nd,mtime:f.lastModified(),partial:seen>=50000]});";
    }

    /**
     * Limpieza estilo «clean» de FileBot: borra cada carpeta de origen (con sus restos .nfo/.txt/imágenes/subs/samples)
     * SOLO si ya no contiene vídeos reales (>50 MB y que no sean «sample»). Nunca toca las rutas protegidas.
     */
    static final String CLUTTER = "(?i).*\\\\.(jpg|jpeg|png|gif|nfo|xml|htm|html|log|srt|sub|idx|ass|ssa|md5|sfv|txt|rtf|url|db|tbn|torrent|exe|lnk|par2|nzb)$";


    /**
     * dirs: carpetas de origen a borrar si ya no tienen vídeos reales.
     * files: vídeos sueltos ya movidos; se borran sus restos hermanos (mismo nombre base y extensión de «basura»).
     */
    public static String cleanup(List<String> dirs, List<String> files, List<String> protectedRoots, String base) {
        return "def V='" + VIDEO + "';def C='" + CLUTTER + "';def dirs=" + list(dirs) + ";def files=" + list(files) + ";def prot=" + list(protectedRoots) + ";def B=" + str(base) + ";"
                + "def within={String p->B=='/'?p.startsWith('/'):p.startsWith(B+'/')};def depth={String p->B=='/'?p.count('/'):p.substring(B.length()).count('/')};"
                + "def safe={String cp->within(cp)&&!prot.any{r->cp==r||cp.startsWith(r+'/')}};"
                + "def out=dirs.collect{p->def d=new File(p);"
                + "if(!d.isDirectory())return [path:p,status:'missing'];"
                + "def cp=d.canonicalPath;"
                + "if(!safe(cp)||depth(cp)<2||prot.any{r->r.startsWith(cp+'/')})return [path:p,status:'protected'];"
                + "def real=[];def all=0;d.eachFileRecurse(groovy.io.FileType.FILES){f->all++;if(f.name==~V&&!(f.name=~/(?i)\\bsample\\b/)&&f.length()>50L*1024*1024)real<<f.name};"
                + "if(real)return [path:p,status:'kept',videos:real.size(),names:real.take(5)];"
                + "def ok=d.deleteDir();[path:p,status:ok?'deleted':'failed',files:all]};"
                + "out+=files.collect{p->def f=new File(p);def dir=f.parentFile;if(dir==null||!dir.isDirectory()||!safe(dir.canonicalPath))return [path:p,status:'protected'];"
                + "def bn=f.name.contains('.')?f.name.substring(0,f.name.lastIndexOf('.')):f.name;"
                + "def del=(dir.listFiles()?:[]).findAll{it.isFile()&&it.name.startsWith(bn+'.')&&it.name==~C}.collect{it.delete()?it.name:null}.findAll{it};"
                + "[path:p,status:'sidecars',deleted:del]};"
                + "emit(out);";
    }

    /** Vídeos de una carpeta (recursivo) o el propio fichero: [{path,size}] (máx. 400). */
    public static String listVideos(String path) {
        return "def d=new File(" + str(path) + ");def V='" + VIDEO + "';def out=[];"
                + "if(d.isFile()){out<<[path:d.path,size:d.length()]}else if(d.isDirectory()){d.eachFileRecurse(groovy.io.FileType.FILES){f->if(out.size()<400&&f.name==~V)out<<[path:f.path,size:f.length()]}};"
                + "emit(out.sort{it.path.toLowerCase()});";
    }


    /** Cambia el nombre de un fichero o carpeta dentro de su misma carpeta. */
    public static String rename(String path, String newName, List<String> protectedRoots, String base) {
        return "def src=new File(" + str(path) + ");def N=" + str(newName) + ".trim();def prot=" + list(protectedRoots) + ";def B=" + str(base) + ";"
                + "if(!src.exists()){emit([error:'E:missing:'+src.path]);return};"
                + "if(!N||N.contains('/')||N=='.'||N=='..'){emit([error:'E:invalid_name']);return};"
                + "def cp=src.canonicalPath;"
                + "def within={String p->B=='/'?p.startsWith('/'):p.startsWith(B+'/')};def depth={String p->B=='/'?p.count('/'):p.substring(B.length()).count('/')};"
                + "if(!within(cp)||depth(cp)<2||prot.any{r->cp==r}){emit([error:'E:protected']);return};"
                + "def dst=new File(src.parentFile,N);"
                + "if(dst.exists()){emit([error:'E:exists:'+N]);return};"
                + "def ok=src.renameTo(dst);"
                + "if(!ok){try{java.nio.file.Files.move(src.toPath(),dst.toPath());ok=true}catch(Throwable e){emit([error:'E:rename:'+e]);return}};"
                + "emit([ok:true,path:dst.path,dir:dst.isDirectory()]);";
    }

    /** Lista de episodios de una serie (TheMovieDB::TV de FileBot) en el orden indicado. */
    public static String episodes(long id, String order, String lang) {
        return TMDB + "def so=null;try{def c=Class.forName('net.filebot.web.SortOrder');try{so=c.forName(" + str(order) + ")}catch(Throwable e){so=Enum.valueOf(c," + str(order) + ")}}catch(Throwable e){dbg<<'order:'+e};"
                + "def eps=null;try{eps=tv.getEpisodeList(" + id + " as int,so,L(" + str(lang) + "))}catch(Throwable e){dbg<<'list:'+e;"
                + "try{def sr=tvSearch(String.valueOf(" + id + ")," + str(lang) + ").find{(P(it,'id') as String)=='" + id + "'};eps=tv.getEpisodeList(sr,so,L(" + str(lang) + "))}catch(Throwable e2){dbg<<'list2:'+e2}};"
                + "def out=lst(eps).collect{e->def ad=P(e,'airdate');[season:P(e,'season'),episode:P(e,'episode'),special:P(e,'special'),absolute:P(e,'absolute'),"
                + "title:P(e,'title'),airdate:ad?ad.toString():null]};"
                + "emit([results:out,debug:dbg]);";
    }

    /**
     * Mover/probar un plan con el motor integrado (sin apply.groovy). Usa la acción de FileBot
     * (StandardRenameAction) y, si no existe, java.nio.Files.move. Rechaza rutas fuera de la raíz.
     */
    public static String applyPlan(String planJson, String action, String base) {
        return "def plan=new groovy.json.JsonSlurper().parseText(" + str(planJson) + ");def A=" + str(action) + ";def B=" + str(base) + ";"
                + "def within={String p->B=='/'?p.startsWith('/'):(p==B||p.startsWith(B+'/'))};"
                + "def act=null;try{act=Class.forName('net.filebot.StandardRenameAction').valueOf(A.toUpperCase())}catch(Throwable e){};"
                + "emit(plan.collect{x->def f=new File(x.from);def t=new File(x.to);"
                + "if(!within(f.canonicalPath)||!within(t.absolutePath))return [from:x.from,to:x.to,ok:false,error:'E:outside:'+B];"
                + "if(!f.exists())return [from:x.from,to:x.to,ok:false,error:'E:missing:'+x.from];"
                + "if(t.exists()&&f.canonicalPath!=t.canonicalPath)return [from:x.from,to:x.to,ok:false,error:'E:exists:'+t.name];"
                + "if(A=='test')return [from:x.from,to:x.to,ok:true,test:true];"
                + "try{t.parentFile.mkdirs();def r=null;"
                + "if(act!=null){try{r=act.rename(f,t)}catch(Throwable e){r=null}};"
                + "if(r==null||f.exists()){java.nio.file.Files.move(f.toPath(),t.toPath())};"
                + "[from:x.from,to:x.to,ok:t.exists()&&!f.exists()]}catch(Throwable e){[from:x.from,to:x.to,ok:false,error:e.toString()]}});";
    }

    /** Cambiar el nombre de varios ficheros: [{path,name}] (mismas reglas que rename). */
    public static String renameMany(String itemsJson, List<String> protectedRoots, String base) {
        return "def items=new groovy.json.JsonSlurper().parseText(" + str(itemsJson) + ");def prot=" + list(protectedRoots) + ";def B=" + str(base) + ";"
                + "def within={String p->B=='/'?p.startsWith('/'):p.startsWith(B+'/')};def depth={String p->B=='/'?p.count('/'):p.substring(B.length()).count('/')};"
                + "emit(items.collect{x->def src=new File(x.path);def N=(x.name?:'').trim();"
                + "if(!src.exists())return [path:x.path,ok:false,error:'E:missing:'+x.path];"
                + "if(!N||N.contains('/')||N=='.'||N=='..')return [path:x.path,ok:false,error:'E:invalid_name'];"
                + "def cp=src.canonicalPath;if(!within(cp)||depth(cp)<2||prot.any{r->cp==r})return [path:x.path,ok:false,error:'E:protected'];"
                + "def dst=new File(src.parentFile,N);if(dst.exists())return [path:x.path,ok:false,error:'E:exists:'+N];"
                + "def ok=src.renameTo(dst);if(!ok){try{java.nio.file.Files.move(src.toPath(),dst.toPath());ok=true}catch(Throwable e){}};"
                + "[path:x.path,ok:ok,newPath:dst.path]});";
    }

    /**
     * Deshacer: mueve cada «to» de vuelta a «from», en orden inverso al que se hizo. No sobrescribe nada.
     * Quita las carpetas que queden vacías en el destino (sin tocar las raíces protegidas).
     */
    public static String revert(String pairsJson, List<String> protectedRoots, String base) {
        return "def items=new groovy.json.JsonSlurper().parseText(" + str(pairsJson) + ");def prot=" + list(protectedRoots) + ";def B=" + str(base) + ";"
                + "def within={String p->B=='/'?p.startsWith('/'):(p.startsWith(B+'/'))};"
                + "emit(items.reverse().collect{x->def t=new File(x.to);def f=new File(x.from);"
                + "if(!within(t.absolutePath)||!within(f.absolutePath))return [from:x.from,to:x.to,ok:false,error:'E:outside:'+B];"
                + "if(!t.exists())return [from:x.from,to:x.to,ok:false,error:'E:missing:'+x.to];"
                + "if(f.exists())return [from:x.from,to:x.to,ok:false,error:'E:exists:'+f.name];"
                + "try{f.parentFile.mkdirs();java.nio.file.Files.move(t.toPath(),f.toPath());"
                + "def d=t.parentFile;while(d!=null&&within(d.absolutePath)&&!prot.any{r->d.absolutePath==r}&&d.isDirectory()&&!(d.list()?.length)){def up=d.parentFile;if(!d.delete())break;d=up};"
                + "[from:x.from,to:x.to,ok:true]}catch(Throwable e){[from:x.from,to:x.to,ok:false,error:'E:rename:'+e]}});";
    }

    /** Información para depurar la integración con FileBot. */
    public static final String DIAG = "def r=[:];"
            + "try{r.version=Class.forName('net.filebot.Settings').getApplicationIdentifier()}catch(Throwable e){r.version='?'};"
            + "r.java=System.getProperty('java.version');r.groovy=GroovySystem.version;"
            + "def tm=null;try{tm=net.filebot.WebServices.TheMovieDB;r.tmdbClass=tm.getClass().name}catch(Throwable e){r.tmdb=e.toString()};"
            + "try{r.tvClass=net.filebot.WebServices.TheMovieDB_TV.getClass().name}catch(Throwable e){r.tv=e.toString()};"
            + "if(tm){def ms=[];def c=tm.getClass();while(c&&c!=Object){c.declaredMethods.findAll{!it.name.startsWith('lambda')&&it.name=~/(?i)request|search|info|artwork/}.each{ms<<(it.name+'('+it.parameterTypes*.simpleName.join(',')+'):'+it.returnType.simpleName)};c=c.superclass};r.methods=ms.unique().sort();"
            + "try{def tvc=net.filebot.WebServices.TheMovieDB_TV;def ms2=[];def c2=tvc.getClass();while(c2&&c2!=Object){c2.declaredMethods.findAll{!it.name.startsWith('lambda')&&it.name=~/(?i)search|info|artwork|episode/}.each{ms2<<(it.name+'('+it.parameterTypes*.simpleName.join(',')+'):'+it.returnType.simpleName)};c2=c2.superclass};r.tvMethods=ms2.unique().sort()}catch(Throwable e){r.tvMethods=e.toString()};"
            + "try{def x=tm.request('search/tv',[query:'Power'],Locale.forLanguageTag('es-ES'));r.requestType=x?.getClass()?.name;r.requestKeys=(x instanceof Map)?x.keySet().take(20)*.toString():null;r.requestSample=String.valueOf(x).take(400)}catch(Throwable e){r.requestError=e.toString()}};"
            + "emit(r);";

    public static String writePlan(String file, String planJson) {
        return "def f=new File(" + str(file) + ");f.parentFile.mkdirs();f.setText(" + str(planJson) + ",'UTF-8');emit([path:f.path,size:f.length()]);";
    }

    private GCode() {}
}
