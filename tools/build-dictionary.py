import re,json,zlib,struct,collections,sys
D='wn/package/dict/';P={'n':'noun','v':'verb','a':'adj','r':'adv'};NAME={'n':'noun','v':'verb','a':'adjective','s':'adjective','r':'adverb'}
syn={}
for p,f in P.items():
    for l in open(D+'data.'+f,encoding='latin-1'):
        if l[0]==' ': continue
        h,_,g=l.partition(' | ');t=h.split();n=int(t[3],16);w=[re.sub(r'\((a|p|ip)\)$','',t[4+2*i]).replace('_',' ') for i in range(n)];k=4+2*n;pc=int(t[k]);ants=[]
        for i in range(pc):
            q=t[k+1+4*i:k+5+4*i]
            if q[0]=='!': ants.append((q[2],q[1],q[3]))
        g=g.strip();ex=re.findall(r'"([^"]+)"',g);d=re.split(r';\s*"|:\s*"',g)[0].strip().rstrip(';')
        syn[(p,t[0])]=(t[2],w,d,ex,ants)
def cl(s): return re.sub(r'[\t\n|]',' ',s).replace(';',',').strip()
ent=collections.OrderedDict();E=collections.defaultdict(list)
for p,f in P.items():
    for l in open(D+'index.'+f,encoding='latin-1'):
        if l[0]==' ': continue
        t=l.split();w=t[0].replace('_',' ');pc=int(t[3]);tagged=int(t[5+pc]);off=t[6+pc:]
        out=[]
        for o in off[:8 if p!='v' else 10]:
            st,ws,d,ex,an=syn[(p,o)]
            disp=next((x for x in ws if x.lower()==w),w)
            sy=[x for x in ws if x.lower()!=w][:6]; at=[]
            for q,o2,m in an:
                if int(m[:2],16) and ws[int(m[:2],16)-1].lower()==w: at.append(syn[(q if q!='s' else 'a',o2)][1][int(m[2:],16)-1])
            e=next((x for x in ex if re.search(r'\b'+re.escape(w[:max(3,len(w)-2)]),x,re.I)),ex[0] if ex else '')
            out.append((disp,NAME[st],cl(d),cl(e)[:160],';'.join(map(cl,sy)),';'.join(map(cl,at[:3]))))
        E[w].append((tagged,out))
small='''the|determiner|used to point to a particular person or thing already known or about to be named|the book on the table
a|determiner|one, or any one, of a kind|a quiet room
an|determiner|the form of “a” used before a vowel sound|an old house
of|preposition|belonging to, made from, or connected with|the captain of the ship
to|preposition|in the direction of; as far as|they walked to the river
from|preposition|starting at; out of|a letter from home
with|preposition|in the company of; having or using|she came with her brother
without|preposition|not having; not with|a sky without clouds
for|preposition|meant to help or be given to; during|a gift for you
upon|preposition|on; on top of (more formal than “on”)|he laid his hand upon the door
into|preposition|to the inside of|she stepped into the garden
onto|preposition|to a place on|the cat jumped onto the wall
at|preposition|used to show an exact place or time|at the gate at noon
among|preposition|in the middle of; surrounded by|a house among the trees
amongst|preposition|another form of “among”|he stood amongst them
amid|preposition|in the middle of|calm amid the noise
between|preposition|in the space that separates two things|between two hills
beneath|preposition|under; lower than|the ground beneath our feet
beyond|preposition|on the far side of|the fields beyond the town
during|preposition|through the whole of, or at some point in, a time|during the night
until|preposition|up to the time when|wait until morning
till|preposition|up to the time when|till death
towards|preposition|in the direction of|he ran towards the light
toward|preposition|in the direction of|he ran toward the light
unto|preposition|to (old-fashioned)|he said unto them
throughout|preposition|in every part of; during the whole of|throughout the winter
against|preposition|touching for support; opposed to|he leaned against the wall
via|preposition|by way of|to Rome via Paris
despite|preposition|without being stopped by|they went on despite the rain
and|conjunction|used to join words or parts of a sentence|bread and butter
but|conjunction|used to add something that differs or surprises|small but strong
or|conjunction|used to give another choice|tea or coffee
nor|conjunction|and not|neither rich nor poor
if|conjunction|on condition that; supposing that|if it rains, we stay
because|conjunction|for the reason that|he smiled because he knew
although|conjunction|even though|although it was late, she stayed
though|conjunction|even if; however|though tired, he went on
unless|conjunction|except if|do not go unless you must
whether|conjunction|used for a choice between two possibilities|ask whether they are coming
while|conjunction|during the time that; although|he sang while he worked
whilst|conjunction|while|whilst they waited
since|conjunction|from the time when; because|since you ask, I will tell you
than|conjunction|used when comparing|older than the hills
lest|conjunction|for fear that; so as to avoid|he spoke softly lest he wake the child
whereas|conjunction|while on the other hand|he was tall, whereas she was short
whereupon|conjunction|and immediately after that|he bowed, whereupon the crowd cheered
that|pronoun|the person or thing pointed to, or already named|that is my hat
this|pronoun|the person or thing near or just mentioned|this is the place
these|pronoun|the plural of “this”|these are the keys
those|pronoun|the plural of “that”|those were better days
i|pronoun|the person who is speaking or writing|I am here
me|pronoun|the form of “I” used after a verb or preposition|he saw me
my|determiner|belonging to me|my house
mine|pronoun|the one or ones belonging to me|the book is mine
myself|pronoun|the form of “me” used when the speaker also does the action|I hurt myself
you|pronoun|the person or people being spoken to|I will tell you
your|determiner|belonging to you|your turn
yours|pronoun|the one or ones belonging to you|is this yours
yourself|pronoun|the form of “you” used when you also do the action|help yourself
he|pronoun|the man, boy or male animal already named|he opened the door
him|pronoun|the form of “he” used after a verb or preposition|I know him
his|determiner|belonging to him|his coat
himself|pronoun|the form of “him” used when he also does the action|he blamed himself
she|pronoun|the woman, girl or female animal already named|she laughed
her|pronoun|the form of “she” used after a verb or preposition; belonging to her|I saw her take her hat
hers|pronoun|the one or ones belonging to her|the choice was hers
herself|pronoun|the form of “her” used when she also does the action|she dressed herself
it|pronoun|the thing, animal or situation already named|it was raining
its|determiner|belonging to it|the dog wagged its tail
itself|pronoun|the form of “it” used when it also does the action|the door closed itself
we|pronoun|the speaker and one or more other people|we set out early
us|pronoun|the form of “we” used after a verb or preposition|come with us
our|determiner|belonging to us|our town
ours|pronoun|the one or ones belonging to us|victory is ours
ourselves|pronoun|the form of “us” used when we also do the action|we enjoyed ourselves
they|pronoun|the people or things already named; one person whose gender is not stated|they went home
them|pronoun|the form of “they” used after a verb or preposition|I told them
their|determiner|belonging to them|their voices
theirs|pronoun|the one or ones belonging to them|the land was theirs
themselves|pronoun|the form of “them” used when they also do the action|they hid themselves
who|pronoun|what or which person|who is there
whom|pronoun|the form of “who” used after a verb or preposition|to whom did you speak
whose|determiner|belonging to which person|whose hat is this
which|pronoun|what one or ones out of several|which do you want
what|pronoun|used to ask for or speak of a thing not yet known|what is that
whoever|pronoun|any person who|whoever wins
whatever|pronoun|anything that; no matter what|take whatever you need
something|pronoun|a thing not named or known|something moved
anything|pronoun|a thing of any kind|is there anything left
everything|pronoun|all things|everything changed
someone|pronoun|a person not named or known|someone knocked
somebody|pronoun|a person not named or known|somebody called
anyone|pronoun|any person at all|has anyone seen it
anybody|pronoun|any person at all|is anybody there
everyone|pronoun|every person|everyone cheered
everybody|pronoun|every person|everybody knows
none|pronoun|not any; not one|none of them spoke
each|determiner|every one of two or more, taken one at a time|each day
every|determiner|all the members of a group, with no exception|every house
where|adverb|in or to what place|where are you going
when|adverb|at what time; at the time that|when did it happen
why|adverb|for what reason|why did he leave
how|adverb|in what way|how does it work
hence|adverb|for this reason; from this time or place|two days hence
whence|adverb|from what place (old-fashioned)|whence did he come
whither|adverb|to what place (old-fashioned)|whither are you going
thither|adverb|to that place (old-fashioned)|they rode thither
hither|adverb|to this place (old-fashioned)|come hither
wherefore|adverb|for what reason; why (old-fashioned)|wherefore do you weep
wherein|adverb|in which (old-fashioned)|the house wherein he lived
thou|pronoun|you, when speaking to one person (old-fashioned)|thou art my friend
thee|pronoun|the form of “thou” used after a verb or preposition (old-fashioned)|I give thee my word
thy|determiner|your, when speaking to one person (old-fashioned)|thy kingdom
thine|pronoun|yours, when speaking to one person (old-fashioned)|the choice is thine
ye|pronoun|you, when speaking to several people (old-fashioned)|come, all ye faithful
could|verb|the past form of “can”; used for what is possible|it could rain
should|verb|used to say what is right or likely|you should rest
would|verb|the past form of “will”; used for what might happen|I would go if I could
might|verb|used to say that something is possible|it might be true
shall|verb|will, especially with “I” and “we”|we shall see
hath|verb|has (old-fashioned)|he hath spoken
doth|verb|does (old-fashioned)|she doth protest
art|verb|are, used with “thou” (old-fashioned)|thou art kind
hast|verb|have, used with “thou” (old-fashioned)|thou hast seen it
'tis|contraction|it is (old-fashioned)|'tis true
'twas|contraction|it was (old-fashioned)|'twas a cold night
oh|exclamation|used to show surprise, joy, pain or another strong feeling|oh, how lovely
else|adverb|other; besides; if not|what else did he say
ought|verb|used to say what is right or likely|you ought to rest
whoso|pronoun|whoever (old-fashioned)|whoso finds it may keep it
cannot|verb|is not able to; must not|I cannot stay
whichever|pronoun|any one out of a group|take whichever you like
whomever|pronoun|the form of “whoever” used after a verb or preposition|ask whomever you trust
whosoever|pronoun|whoever (old-fashioned)|whosoever enters here
whereby|adverb|by which; because of which|a plan whereby all may share
oneself|pronoun|a person’s own self|one must look after oneself
thyself|pronoun|yourself (old-fashioned)|know thyself
whenever|conjunction|at any time that; every time that|come whenever you like
wherever|conjunction|in or to any place that|he goes wherever he likes
amidst|preposition|in the middle of|calm amidst the storm
versus|preposition|against; compared with|town versus country
hey|exclamation|used to call for attention or show surprise|hey, look at this
ah|exclamation|used to show pleasure, surprise or understanding|ah, there you are
aye|exclamation|yes (used at sea, in Scotland and in northern England)|aye, captain
ere|preposition|before (old-fashioned)|ere the sun had set
shalt|verb|shall, used with “thou” (old-fashioned)|thou shalt not steal
dost|verb|do, used with “thou” (old-fashioned)|dost thou hear me
didst|verb|did, used with “thou” (old-fashioned)|didst thou see it
wast|verb|were, used with “thou” (old-fashioned)|thou wast there
wert|verb|were, used with “thou” (old-fashioned)|if thou wert here
shan't|contraction|shall not|
can't|contraction|cannot|
won't|contraction|will not|
ain't|contraction|am not, is not or are not (informal)|
i'm|contraction|I am|
let's|contraction|let us|
o'er|contraction|over (old-fashioned)|
e'en|contraction|even (old-fashioned)|
ne'er|contraction|never (old-fashioned)|
ma'am|contraction|madam|
it's|contraction|it is, or it has|
that's|contraction|that is, or that has|
there's|contraction|there is, or there has|
what's|contraction|what is, or what has|
who's|contraction|who is, or who has|
he's|contraction|he is, or he has|
she's|contraction|she is, or she has|
where's|contraction|where is, or where has|
here's|contraction|here is|
don't|contraction|do not|
doesn't|contraction|does not|
didn't|contraction|did not|
isn't|contraction|is not|
aren't|contraction|are not|
wasn't|contraction|was not|
weren't|contraction|were not|
haven't|contraction|have not|
hasn't|contraction|has not|
hadn't|contraction|had not|
couldn't|contraction|could not|
wouldn't|contraction|would not|
shouldn't|contraction|should not|
mustn't|contraction|must not|
mightn't|contraction|might not|
needn't|contraction|need not|
i'll|contraction|I will|
i'd|contraction|I had, or I would|
you'll|contraction|you will|
you'd|contraction|you had, or you would|
he'll|contraction|he will|
he'd|contraction|he had, or he would|
she'll|contraction|she will|
she'd|contraction|she had, or she would|
it'll|contraction|it will|
it'd|contraction|it had, or it would|
we'll|contraction|we will|
we'd|contraction|we had, or we would|
they'll|contraction|they will|
they'd|contraction|they had, or they would|
that'll|contraction|that will|
that'd|contraction|that had, or that would|
there'll|contraction|there will|
there'd|contraction|there had, or there would|
who'll|contraction|who will|
who'd|contraction|who had, or who would|
i've|contraction|I have|
you've|contraction|you have|
we've|contraction|we have|
they've|contraction|they have|
you're|contraction|you are|
we're|contraction|we are|
they're|contraction|they are|'''
extra={}
for l in small.split('\n'):
    w,p,d,e=l.split('|');extra.setdefault(w,[]).append((w[0].upper()+w[1:] if w=='i' or w.startswith("i'") else w,p,cl(d),cl(e),'',''))
A={'AA':'ɑ','AE':'æ','AH':'ʌ','AO':'ɔ','AW':'aʊ','AY':'aɪ','B':'b','CH':'tʃ','D':'d','DH':'ð','EH':'ɛ','ER':'ɝ','EY':'eɪ','F':'f','G':'ɡ','HH':'h','IH':'ɪ','IY':'i','JH':'dʒ','K':'k','L':'l','M':'m','N':'n','NG':'ŋ','OW':'oʊ','OY':'ɔɪ','P':'p','R':'ɹ','S':'s','SH':'ʃ','T':'t','TH':'θ','UH':'ʊ','UW':'u','V':'v','W':'w','Y':'j','Z':'z','ZH':'ʒ'}
ON={'P','B','T','D','K','G','F','V','TH','DH','S','Z','SH','ZH','HH','CH','JH','M','N','L','R','W','Y'}
CL={'P L','P R','B L','B R','T R','D R','K L','K R','G L','G R','F L','F R','S P','S T','S K','S M','S N','S L','S W','TH R','SH R','T W','K W','P Y','B Y','K Y','M Y','F Y','V Y','HH Y','S P R','S T R','S K R','S P L','S K W'}
def ipa(a):
    t=a.split('#')[0].split();v=[i for i,x in enumerate(t) if x[-1].isdigit()];mark={}
    for n,i in enumerate(v):
        s=t[i][-1]
        if s in '12' and len(v)>1:
            lo=v[n-1]+1 if n else 0;st=lo if n==0 else i
            if n:
                for j in range(lo,i+1):
                    c=t[j:i]
                    if not c or (len(c)==1 and c[0] in ON) or ' '.join(c) in CL: st=j;break
            mark[st]='ˈ' if s=='1' else 'ˌ'
    o=''
    for i,x in enumerate(t):
        o+=mark.get(i,'');k=x.rstrip('012');o+={'AH0':'ə','ER0':'ɚ'}.get(x,A[k])
    return o
cmu={}
for m in re.finditer(r'"((?:[^"\\]|\\.)+)": "([^"]+)"',open('cmu/package/index.js',encoding='utf8').read()): cmu[m[1]]=ipa(m[2])
lines={}
for w in set(E)|set(extra):
    g=sorted(E.get(w,[]),key=lambda x:-x[0]);s=extra.get(w,[])+[x for _,o in g for x in o]
    disp=s[0][0]
    lines[w]='\t'.join([w,disp,cmu.get(w,'')]+['|'.join(x[1:]) for x in s[:16]])
# irregular forms point at their word
red={}
for k in lines:
    if k.endswith('man') and ' ' not in k and len(k)>3 and k[:-2]+'en' not in lines: red[k[:-2]+'en']=[k]
for f in ('noun','verb','adj','adv'):
    for k,v in json.load(open(f'lem/package/dict/{f}.exc.json')):
        v=v if isinstance(v,str) else v[0];k=k.replace('_',' ');v=v.replace('_',' ')
        if v in lines and k!=v: red.setdefault(k,[]); red[k]+=[v] if v not in red[k] else []
for k,v in red.items():
    if k in lines: lines[k]+= '\t>'+';'.join(v)
    else: lines[k]='\t'.join([k,k,cmu.get(k,''),'>'+';'.join(v)])
keys=sorted(lines,key=lambda s:s.encode('utf-16-be'));print(len(keys),len(red))
blocks=[];cur=[];n=0
for k in keys:
    b=(lines[k]+'\n').encode();cur.append(b);n+=len(b)
    if n==len(b): first=k
    if n>48000: blocks.append((first,b''.join(cur)));cur=[];n=0
if cur: blocks.append((first,b''.join(cur)))
head=b'';body=b''
for f,b in blocks: z=zlib.compress(b,9);k=f.encode();head+=struct.pack('>H',len(k))+k+struct.pack('>II',len(body),len(z));body+=z
open(sys.argv[1],'wb').write(struct.pack('>4sII',b'BWD1',len(blocks),len(head))+head+body);print(len(blocks),12+len(head)+len(body))
for k in ('mice','went','melancholy','the','leaves','thou','fathom'): print(lines[k][:420])
